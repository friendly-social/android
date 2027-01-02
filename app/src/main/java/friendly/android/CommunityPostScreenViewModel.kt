package friendly.android

import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import friendly.query.QueryClient
import friendly.query.QueryFetchResult
import friendly.query.QueryKey
import friendly.query.query
import friendly.query.save
import friendly.sdk.CommunityPostDetails
import friendly.sdk.CommunityPostReply
import friendly.sdk.CommunityPostRichPayload
import friendly.sdk.FileDescriptor
import friendly.sdk.FriendlyClient
import friendly.sdk.FriendlyCommunityClient
import friendly.sdk.FriendlyCommunityClient.Details2Result
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class CommunityPostScreenViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val client: FriendlyClient,
    private val authStorage: AuthStorage,
    private val db: FriendlyDatabase,
    private val createPostUseCase: CreatePostUseCase,
) : ViewModel() {
    private val route = savedStateHandle
        .toRoute<FriendlyNavGraph.Home.CommunityPost>(CommunityPostTypeMap)
    private val descriptor = route.descriptor.typed()

    private val queryClient = QueryClient<CommunityPost>(
        cache = roomQueryCache(
            dao = db.queryItemDao(),
            itemSerializable = { it.serializable() },
            itemTyped = { it.typed() },
        ),
        scope = viewModelScope,
    )

    private data class CommunityPostScreenVmState(
        val isReplySending: Boolean = false,
        val sharingState: SharingState = None,
    ) {
        fun toUiState(): CommunityPostScreenUiState =
            CommunityPostScreenUiState(
                isReplySending = isReplySending,
                sharingState = sharingState,
            )
    }

    private val _state = MutableStateFlow(CommunityPostScreenVmState())

    private val auth = authStorage.getAuth()
    private val userId = authStorage.getUserId()

    val state: StateFlow<CommunityPostScreenUiState> = _state
        .map(CommunityPostScreenVmState::toUiState)
        .stateIn(viewModelScope, Eagerly, CommunityPostScreenUiState())

    val replyPostTextState = TextFieldState()

    val query = queryClient.query(
        key = QueryKey("community-post-${descriptor.id.long}"),
        retriesOnRefresh = 3,
        retryDelay = 300.milliseconds,
        fetch = {
            val detailsResult = client.community
                .details2(authStorage.getAuth(), descriptor)
            when (detailsResult) {
                is Details2Result.IOError,
                is Details2Result.ServerError,
                is Details2Result.Unauthorized,
                is Details2Result.NotFound,
                -> QueryFetchResult.Failure

                is Details2Result.Success -> {
                    val post = CommunityPost(
                        details = detailsResult.post,
                        upstream = detailsResult.upstream,
                        replies = detailsResult.replies,
                    )
                    if (post.details is Plain) {
                        val shared = post.details.sharedBy
                            .any { it.id == userId }
                        if (shared) {
                            _state.update { it.copy(sharingState = Shared) }
                        }
                    }
                    QueryFetchResult.Success(post)
                }
            }
        },
    )

    val postCreatedByUser = query.data
        .mapNotNull { data ->
            val auth = authStorage.getAuth()
            val postDetails = data.item ?: return@mapNotNull null
            return@mapNotNull when (val details = postDetails.details) {
                is Deleted -> return@mapNotNull null

                is Plain -> {
                    details.owner.id == auth.id
                }
            }
        }
        .stateIn(viewModelScope, Eagerly, false)

    init {
        viewModelScope.launch {
            launch { client.community.read(auth, descriptor) }
            query.data
                .filter { it.fetch is Idle }
                .collect { state ->
                    state.item?.let { post ->
                        val replies = post.replies.data
                        for (reply in replies) {
                            val postsToFetch = when (reply) {
                                is CommunityPostReply.Single ->
                                    listOf(reply.post)

                                is CommunityPostReply.Thread ->
                                    reply.thread
                            }

                            for (postToFetch in postsToFetch) {
                                queryClient.save(
                                    key = QueryKey(
                                        "community-post-${postToFetch.id.long}",
                                    ),
                                    retries = 3,
                                    retryDelay = 300.milliseconds,
                                    fetch = {
                                        fetchCommunityPostDetails(
                                            postToFetch,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
        }
    }

    private suspend fun fetchCommunityPostDetails(
        reply: CommunityPostDetails,
    ): QueryFetchResult<CommunityPost> {
        val detailsResult = client.community.details2(
            authorization = authStorage.getAuth(),
            descriptor = reply.descriptor,
        )
        return when (detailsResult) {
            is Details2Result.IOError,
            is Details2Result.ServerError,
            is Details2Result.Unauthorized,
            is Details2Result.NotFound,
            -> QueryFetchResult.Failure

            is Details2Result.Success -> {
                QueryFetchResult.Success(
                    CommunityPost(
                        details = detailsResult.post,
                        replies = detailsResult.replies,
                        upstream = detailsResult.upstream,
                    ),
                )
            }
        }
    }

    fun fileUri(fileDescriptor: FileDescriptor): Uri =
        client.files.getEndpoint(fileDescriptor).string.toUri()

    fun sendReply() {
        val isPostTextValid = CommunityPostRichPayload
            .validate(replyPostTextState.string)
        if (!isPostTextValid) return

        viewModelScope.launch {
            _state.update { it.copy(isReplySending = true) }
            val result = createPostUseCase(
                text = replyPostTextState.string, // TODO: entities support
                replyTo = route.descriptor.typed(),
            )
            when (result) {
                is FriendlyCommunityClient.PostResult.IOError,
                is NotFound,
                is FriendlyCommunityClient.PostResult.ServerError,
                is FriendlyCommunityClient.PostResult.EntityNotAllowed,
                is FriendlyCommunityClient.PostResult.Unauthorized,
                -> TODO()

                is FriendlyCommunityClient.PostResult.Success -> {
                    replyPostTextState.clearText()
                    // todo error handling must be here
                    query.refresh()
                }

                null -> TODO()
            }
            _state.update { it.copy(isReplySending = false) }
        }
    }

    fun onUserReplied() {
        query.refresh()
    }

    fun deletePost(onSuccess: () -> Unit) {
        viewModelScope.launch {
            val postId = route.descriptor.id
            val result = client.community.delete(
                authorization = authStorage.getAuth(),
                id = postId.typed(),
            )
            when (result) {
                is IOError,
                is NotFound,
                is ServerError,
                is Unauthorized,
                -> {
                    // TODO: fire some unsuccess event here
                }

                is Success -> {
                    query.refresh()
                    onSuccess()
                }
            }
        }
    }

    fun unshare() {
        viewModelScope.launch {
            _state.update { it.copy(sharingState = Sharing) }
            val shareResult = client.community
                .unshare(auth, descriptor)
            when (shareResult) {
                is IOError,
                is NotFound,
                is ServerError,
                is Unauthorized,
                -> {
                    _state.update { it.copy(sharingState = Shared) }
                }

                is Ok -> {
                    _state.update { it.copy(sharingState = None) }
                }
            }
        }
    }

    fun share() {
        viewModelScope.launch {
            _state.update { it.copy(sharingState = Sharing) }
            val shareResult = client.community.share(auth, descriptor)
            when (shareResult) {
                is Forbidden,
                is IOError,
                is NotFound,
                is ServerError,
                is Unauthorized,
                -> {
                    _state.update { it.copy(sharingState = None) }
                }

                is Ok -> {
                    _state.update { it.copy(sharingState = Shared) }
                }
            }
        }
    }

    fun sendQuickReaction(reaction: String) {
        viewModelScope.launch {
            _state.update { it.copy(isReplySending = true) }
            val result = createPostUseCase(
                text = reaction,
                replyTo = route.descriptor.typed(),
            )
            when (result) {
                is Success -> query.refresh()
                else -> Unit
            }
            _state.update { it.copy(isReplySending = false) }
        }
    }
}
