package friendly.android

import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import friendly.android.CreatePostDialogEvent.UserMentionsResult
import friendly.android.FriendlyNavGraph.Home.CreatePostDialog
import friendly.android.RichEntityContent.Mention
import friendly.query.QueryClient
import friendly.query.QueryFetchResult
import friendly.query.QueryKey
import friendly.query.query
import friendly.sdk.CommunityPostDescriptor
import friendly.sdk.CommunityPostRichPayload
import friendly.sdk.FriendlyFilesClient
import friendly.sdk.FriendlyNetworkClient
import friendly.sdk.NetworkDetails
import friendly.sdk.RichEntityId
import friendly.sdk.RichPayload
import friendly.sdk.UserDetails
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.Boolean
import kotlin.time.Duration.Companion.milliseconds

private data class CreatePostDialogVmState(
    val saved: Boolean,
    val isSending: Boolean,
    val usersToMention: List<UserDetails>,
    val private: Boolean,
    val uploadingMedia: Boolean,
) {
    fun toUiState(): CreatePostDialogUiState = CreatePostDialogUiState(
        saved = saved,
        isSending = isSending,
        usersToMention = usersToMention,
        private = private,
        uploadingMedia = uploadingMedia,
    )
}

class CreatePostDialogViewModel(
    savedStateHandle: SavedStateHandle,
    private val create: CreatePostUseCase,
    private val draft: PostDraftStorage,
    private val db: FriendlyDatabase,
    private val authStorage: AuthStorage,
    private val networkClient: FriendlyNetworkClient,
    private val uploadImage: ImageUploadUseCase,
    private val filesClient: FriendlyFilesClient,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<CreatePostDialog>(
        typeMap = CreatePostDialogTypeMap,
    )

    val replyTo: CommunityPostDescriptor? = route.replyTo?.typed()

    val initialText: String = draft.get() ?: ""

    val richTextFieldState = RichCommunityPostTextFieldState()
    val textState = richTextFieldState.textState

    private val _state = MutableStateFlow(
        CreatePostDialogVmState(
            saved = draft.get() != null,
            isSending = false,
            usersToMention = emptyList(),
            private = false,
            uploadingMedia = false,
        ),
    )

    val state: StateFlow<CreatePostDialogUiState> = _state
        .map(CreatePostDialogVmState::toUiState)
        .stateIn(
            scope = viewModelScope,
            started = Eagerly,
            CreatePostDialogUiState(
                saved = false,
                isSending = false,
                usersToMention = emptyList(),
                private = false,
                uploadingMedia = false,
            ),
        )

    private val _events = MutableSharedFlow<CreatePostDialogEvent>()
    val events: SharedFlow<CreatePostDialogEvent> = _events.asSharedFlow()

    fun onAttachMedia(uri: Uri) {
        _state.update { it.copy(uploadingMedia = true) }
        viewModelScope.launch {
            val uploadResult = uploadImage(
                uri = uri,
            ) { percentageFlow ->
                percentageFlow.collect { percentage ->
                    Log.d(
                        "CreatePostDialog",
                        "Image upload: ${percentage.float}",
                    )
                }
            }
            when (uploadResult) {
                is IOError -> {
                    // TODO: send an event
                }

                is ServerError -> {
                    // TODO: send an event
                }

                is Success -> {
                    val descriptor = uploadResult.descriptor
                    val endpointUri = filesClient
                        .getEndpoint(descriptor).string
                        .toUri()
                    richTextFieldState.insertImageToSelection(
                        model = endpointUri,
                        fileDescriptor = descriptor,
                    )
                }
            }
            _state.update { it.copy(uploadingMedia = false) }
        }
    }

    val queryClient = QueryClient<NetworkDetails>(
        cache = roomQueryCache(
            dao = db.queryItemDao(),
            itemSerializable = { it.serializable() },
            itemTyped = { it.typed() },
        ),
        scope = viewModelScope,
    )

    private val networkQuery = queryClient.query(
        key = QueryKey("network-list"),
        retriesOnRefresh = 3,
        retryDelay = 300.milliseconds,
        fetch = {
            when (val result = networkClient.details(authStorage.getAuth())) {
                is IOError,
                is ServerError,
                is Unauthorized,
                -> QueryFetchResult.Failure

                is Success -> QueryFetchResult.Success(result.details)
            }
        },
    )

    fun onSearchAllUsers() {
        viewModelScope.launch {
            val network = networkQuery.data.value.item ?: return@launch
            _state.update { it.copy(usersToMention = network.friends) }
            _events.emit(UserMentionsResult)
        }
    }

    fun onSearchUsers(query: String) {
        viewModelScope.launch {
            val snapshot = networkQuery.data.value
            val networkDetails = snapshot.item ?: snapshot
                .takeIf { it.fetch is Loading }
                ?.let {
                    withTimeoutOrNull(300.milliseconds) {
                        networkQuery.data.first { it.item != null }.item
                    }
                }
            networkDetails ?: return@launch
            val processedQuery = query.lowercase().trim()
            val matchingFriends = networkDetails.friends.filter {
                it.nickname.string.lowercase().matchesFuzzy(processedQuery)
            }
            _state.update { it.copy(usersToMention = matchingFriends) }
            _events.emit(UserMentionsResult)
        }
    }

    fun onPostTextChange() {
        if (textState.text.toString().isBlank()) {
            draft.clear()
        }
        _state.update { it.copy(saved = false) }
    }

//    fun saveDraft() {
//        draft.store(postTextState.text.toString())
//        _state.update { it.copy(saved = true) }
//    }

    fun create(onCreate: () -> Unit) {
        if (CommunityPostRichPayload.validate(textState.string)) {
            viewModelScope.launch {
                _state.update { it.copy(isSending = true) }
                draft.clear()
                val hasAnyMentions = richTextFieldState.hasAnyMentions
                create(
                    payload = buildCommunityPostRichPayload(
                        richTextFieldState = richTextFieldState,
                        filesClient = filesClient,
                    ),
                    replyTo = replyTo,
                    private = hasAnyMentions && _state.value.private,
                )
                // todo do some events here
                onCreate()
            }
        }
    }

    fun togglePostPrivacy() {
        val inverted = !_state.value.private
        _state.update { it.copy(private = inverted) }
    }
}

private val RichCommunityPostTextFieldState.hasAnyMentions: Boolean
    get() =
        this.displayedEntities().values.any { it is Mention }

private fun buildCommunityPostRichPayload(
    richTextFieldState: RichCommunityPostTextFieldState,
    filesClient: FriendlyFilesClient,
): CommunityPostRichPayload {
    val displayedEntities = richTextFieldState.displayedEntities()
    val rawTextFieldString = richTextFieldState.textState.string
    val markdown = displayedEntities.keys
        .fold(rawTextFieldString) { accumulated, entityId ->
            val entityCharacter = (0xE000 + entityId).toChar()
            when (val entity = displayedEntities[entityId]) {
                is Image -> {
                    val endpoint = filesClient
                        .getEndpoint(entity.fileDescriptor)
                    accumulated.replace(
                        entityCharacter.toString(),
                        "![](${endpoint.string})",
                    )
                }

                is Mention -> {
                    accumulated.replace(
                        entityCharacter.toString(),
                        "![](friendly://entity?id=$entityId)",
                    )
                }

                null -> accumulated
            }
        }
    val entities = displayedEntities
        .mapNotNull { [id, entity] ->
            val richEntity = when (entity) {
                is Image -> return@mapNotNull null

                is Mention -> {
                    RichPayload.Mention(entity.userDescriptor.id)
                }
            }
            RichEntityId(id.toLong()) to richEntity
        }
        .toMap()
    return CommunityPostRichPayload.orThrow(
        markdown = markdown,
        entities = entities,
    )
}

private fun String.matchesFuzzy(query: String): Boolean {
    query.fold(-1) { index, char ->
        indexOf(char, index + 1)
            .takeIf { it >= 0 } ?: return false
    }
    return true
}
