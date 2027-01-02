package friendly.android

import friendly.sdk.CommunityPostDescriptor
import friendly.sdk.CommunityPostPayload
import friendly.sdk.CommunityPostRichPayload
import friendly.sdk.FriendlyCommunityClient

class CreatePostUseCase(
    private val client: FriendlyCommunityClient,
    private val authStorage: AuthStorage,
) {
    suspend operator fun invoke(
        text: String,
        replyTo: CommunityPostDescriptor?,
        continueThread: Boolean = false,
    ): FriendlyCommunityClient.PostResult? {
        return client.post(
            authorization = authStorage.getAuth(),
            payload = CommunityPostPayload(
                rich = when (val rich = CommunityPostRichPayload.of(text)) {
                    is CommunityPostRichPayload.Of.Fail -> return null
                    is CommunityPostRichPayload.Of.Ok -> rich.payload
                },
                replyTo = replyTo?.let { descriptor ->
                    CommunityPostPayload.ReplyTo(
                        post = descriptor,
                        continueThread = continueThread,
                    )
                },
            ),
        )
    }

    suspend operator fun invoke(
        payload: CommunityPostRichPayload,
        replyTo: CommunityPostDescriptor?,
        private: Boolean = false,
        continueThread: Boolean = false,
    ): FriendlyCommunityClient.PostResult? = client.post(
        authorization = authStorage.getAuth(),
        payload = CommunityPostPayload(
            rich = payload,
            replyTo = replyTo?.let { descriptor ->
                CommunityPostPayload.ReplyTo(
                    post = descriptor,
                    continueThread = continueThread,
                )
            },
            private = private,
        ),
    )
}
