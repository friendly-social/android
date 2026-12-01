package friendly.android

import friendly.sdk.CommunityPostRichPayload

// TODO: replace this one with
fun CommunityPostRichPayload.Companion.validate(string: String): Boolean =
    string.length < CommunityPostRichPayload.MaxLength && string.isNotBlank()
