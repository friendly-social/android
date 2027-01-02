package friendly.android

import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import friendly.query.InfiniteQueryClient
import friendly.query.InfiniteQueryConfig
import friendly.query.InfiniteQueryFetchResult
import friendly.query.QueryKey
import friendly.query.infiniteQuery
import friendly.sdk.ActivityDetails
import friendly.sdk.CursorId
import friendly.sdk.FileDescriptor
import friendly.sdk.FriendlyClient
import io.ktor.client.call.NoTransformationFoundException
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class ActivityScreenViewModel(
    private val authStorage: AuthStorage,
    private val client: FriendlyClient,
    private val db: FriendlyDatabase,
) : ViewModel() {
    private val infiniteQueryClient = InfiniteQueryClient(
        cache = roomInfiniteQueryCache(
            itemSerializable = { item: ActivityDetails ->
                item.serializable()
            },
            itemTyped = {
                it.typed()
            },
            cursorSerializable = { cursor: CursorId ->
                cursor.serializable()
            },
            cursorTyped = {
                it.typed()
            },
            db = db.pagingCacheDao(),
        ),
        queryScope = viewModelScope,
    )

    val activity = infiniteQueryClient.infiniteQuery(
        config = InfiniteQueryConfig(
            key = QueryKey("activity"),
            retryDelay = 100.milliseconds,
        ),
        fetch = { cursor ->
            val result = client.activity.list(
                authorization = authStorage.getAuth(),
                cursorId = cursor,
            )

            when (result) {
                is IOError,
                is ServerError,
                is Unauthorized,
                -> InfiniteQueryFetchResult.Failure

                is Success -> InfiniteQueryFetchResult.Success(
                    value = result.cursor.data,
                    nextCursor = result.cursor.nextId,
                )
            }
        },
    )

    init {
        viewModelScope.launch {
            // TODO: remove the try-catch once the backend response
            //  acknowledgeUnreads will be fixed
            try {
                client.activity.acknowledgeUnreads(authStorage.getAuth())
            } catch (exception: NoTransformationFoundException) {
                Log.e("ActivityScreen", exception.message)
            }
        }
    }

    fun avatarUri(descriptor: FileDescriptor): Uri =
        descriptor.let(client.files::getEndpoint).string.toUri()

    fun markRead(activityDetails: ActivityDetails) {
        viewModelScope.launch {
            client.activity.read(
                authorization = authStorage.getAuth(),
                id = activityDetails.id,
            )
            launch { activity.refresh() }
        }
    }
}
