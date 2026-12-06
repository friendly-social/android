package friendly.android

sealed interface OtaAppSource {
    data class StableRelease(
        val version: FriendlyVersion,
        val buildNumber: BuildNumber,
    ) : OtaAppSource

    data class Nightly(val commit: CommitHash, val buildNumber: BuildNumber) :
        OtaAppSource

    data object None : OtaAppSource

    // Future:
    // data object PlayStore : AppSource
}
