package friendly.android

import androidx.compose.foundation.text.input.TextFieldState
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import friendly.android.CreatePostDialogEvent.UserMentionsResult
import friendly.android.FriendlyNavGraph.Home.CreatePostDialog
import friendly.query.QueryClient
import friendly.query.QueryFetchResult
import friendly.query.QueryKey
import friendly.query.query
import friendly.sdk.CommunityPostDescriptor
import friendly.sdk.CommunityPostRichPayload
import friendly.sdk.FriendlyNetworkClient
import friendly.sdk.NetworkDetails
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
import kotlin.time.Duration.Companion.milliseconds

private data class CreatePostDialogVmState(
    val saved: Boolean,
    val isSending: Boolean,
    val usersToMention: List<UserDetails>,
) {
    fun toUiState(): CreatePostDialogUiState = CreatePostDialogUiState(
        saved = saved,
        isSending = isSending,
        usersToMention = usersToMention,
    )
}

class CreatePostDialogViewModel(
    savedStateHandle: SavedStateHandle,
    private val create: CreatePostUseCase,
    private val draft: PostDraftStorage,
    private val db: FriendlyDatabase,
    private val authStorage: AuthStorage,
    private val networkClient: FriendlyNetworkClient,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<CreatePostDialog>(
        typeMap = CreatePostDialogTypeMap,
    )

    val replyTo: CommunityPostDescriptor? = route.replyTo?.typed()

    val initialText: String = draft.get() ?: ""

    val postTextState = TextFieldState(initialText)

    private val _state = MutableStateFlow(
        CreatePostDialogVmState(
            saved = draft.get() != null,
            isSending = false,
            usersToMention = emptyList(),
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
            ),
        )

    private val _events = MutableSharedFlow<CreatePostDialogEvent>()
    val events: SharedFlow<CreatePostDialogEvent> = _events.asSharedFlow()

    fun onAttachMedia(
        // TODO
    ) {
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
        if (postTextState.text.toString().isBlank()) {
            draft.clear()
        }
        _state.update { it.copy(saved = false) }
    }

    fun saveDraft() {
        draft.store(postTextState.text.toString())
        _state.update { it.copy(saved = true) }
    }

    fun create(onCreate: () -> Unit) {
        if (CommunityPostRichPayload.validate(postTextState.string)) {
            viewModelScope.launch {
                _state.update { it.copy(isSending = true) }
                // TODO: introduce entities
                create(text = postTextState.string, replyTo = replyTo)
                draft.clear()
                // todo do some events here
                onCreate()
            }
        }
    }
}

private fun String.matchesFuzzy(query: String): Boolean {
    query.fold(-1) { index, char ->
        indexOf(char, index + 1)
            .takeIf { it >= 0 } ?: return false
    }
    return true
}
