package friendly.android

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.HttpStatement
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

class OtaClient(
    private val appSource: OtaAppSource,
    private val workManager: WorkManager,
    private val ktorClient: HttpClient,
    private val apkInstaller: ApkInstaller,
    private val context: Context,
) {
    suspend fun state(): OtaState? = when (appSource) {
        is Nightly -> {
            val client = NightlyReleaseClient(
                appSource = appSource,
                ktorClient = ktorClient,
            )
            client.state()
        }

        is StableRelease -> {
            val client = StableReleaseClient(
                appSource = appSource,
                ktorClient = ktorClient,
            )
            client.state()
        }

        is None -> return null
    }

    fun enqueueDownload(
        buildNumber: BuildNumber,
        downloadUrl: String,
        fileSize: Long,
    ) {
        val request = OneTimeWorkRequestBuilder<OtaDownloadWorker>()
            .setInputData(
                workDataOf(
                    OtaDownloadWorker.KEY_URL to downloadUrl,
                    OtaDownloadWorker.KEY_BUILD_NUMBER to buildNumber.int,
                    OtaDownloadWorker.KEY_FILE_SIZE to fileSize,
                ),
            )
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED).build(),
            )
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName = OtaDownloadWorker.workName(buildNumber),
            existingWorkPolicy = ExistingWorkPolicy.KEEP,
            request = request,
        )
    }

    fun startInstallation(buildNumber: BuildNumber) {
        val apkPath = context.createOtaApkPath(buildNumber)
        apkInstaller.install(apkPath)
    }
}

@Serializable
private data class LatestReleaseResponse(
    @SerialName("tag_name")
    val tagName: String,
    @SerialName("assets")
    val assets: List<ReleaseAsset>,
    @SerialName("updated_at")
    val updatedAt: String,
) {
    @Serializable
    data class ReleaseAsset(
        @SerialName("browser_download_url")
        val url: String,
        @SerialName("name")
        val name: String,
        @SerialName("size")
        val size: Long,
    )
}

private class NightlyReleaseClient(
    private val appSource: OtaAppSource.Nightly,
    private val ktorClient: HttpClient,
) {
    private val nightlyReleaseUrl =
        "https://api.github.com/repos/friendly-social/android/releases/tags/nightly"
    private val latestCommitUrl =
        "https://api.github.com/repos/friendly-social/android/commits/main"

    data class LatestNightlyRelease(
        val commit: CommitHash,
        val buildNumber: BuildNumber,
        val buildDate: Instant,
        val downloadUrl: String,
        val fileSize: Long,
    )

    @Serializable
    private data class CommitsResponse(
        @SerialName("sha")
        val sha: String,
    )

    suspend fun state(): OtaState.Nightly? {
        val latestRelease = getLatestNightlyRelease() ?: return null

        val commitHashChanged = appSource.commit != latestRelease.commit

        return if (!commitHashChanged) {
            OtaState.Nightly.Latest(commitHash = appSource.commit)
        } else {
            OtaState.Nightly.UpdateAvailable(
                previousCommitHash = appSource.commit,
                nextCommitHash = latestRelease.commit,
                nextInstant = latestRelease.buildDate,
                downloadUrl = latestRelease.downloadUrl,
                fileSize = latestRelease.fileSize,
                buildNumber = latestRelease.buildNumber,
            )
        }
    }

    private suspend fun getLatestNightlyRelease(): LatestNightlyRelease? {
        val requestResult = ktorClient.safeGithubRequest(nightlyReleaseUrl) {
            method = Get
        }
        if (requestResult is Success) {
            val nightlyRelease = requestResult.response
                .body<LatestReleaseResponse>()
            val asset = nightlyRelease.assets
                .find { it.name.endsWith(".apk") }
                ?: return null
            val buildNumber = asset.name
                .removeSurrounding("friendly-nightly-", ".apk")
                .toIntOrNull()
                ?.let(BuildNumber::orThrow)
                ?: return null
            return LatestNightlyRelease(
                commit = getLatestCommitHash() ?: return null,
                buildNumber = buildNumber,
                buildDate = Instant.parse(nightlyRelease.updatedAt),
                downloadUrl = asset.url,
                fileSize = asset.size,
            )
        }
        return null
    }

    private suspend fun getLatestCommitHash(): CommitHash? {
        val requestResult = ktorClient.safeGithubRequest(latestCommitUrl) {
            method = Get
        }
        if (requestResult is Success) {
            val commitsResponse = requestResult.response.body<CommitsResponse>()
            return CommitHash(commitsResponse.sha)
        }
        return null
    }
}

private class StableReleaseClient(
    private val appSource: OtaAppSource.StableRelease,
    private val ktorClient: HttpClient,
) {
    private val stableReleaseUrl =
        "https://api.github.com/repos/friendly-social/android/releases/latest"

    data class LatestStableRelease(
        val version: FriendlyVersion,
        val buildNumber: BuildNumber,
        val buildDate: Instant,
        val downloadUrl: String,
        val fileSize: Long,
    )

    suspend fun state(): OtaState.Stable? {
        val latestStableRelease = latestStableRelease() ?: return null

        val versionsAreSame = appSource.version == latestStableRelease.version

        return if (versionsAreSame) {
            OtaState.Stable.Latest(version = appSource.version)
        } else {
            OtaState.Stable.UpdateAvailable(
                previousVersion = appSource.version,
                nextVersion = latestStableRelease.version,
                nextInstant = latestStableRelease.buildDate,
                downloadUrl = latestStableRelease.downloadUrl,
                fileSize = latestStableRelease.fileSize,
                buildNumber = latestStableRelease.buildNumber,
            )
        }
    }

    private suspend fun latestStableRelease(): LatestStableRelease? {
        val requestResult = ktorClient.safeGithubRequest(stableReleaseUrl) {
            method = Get
        }
        if (requestResult !is Success) return null
        val stableRelease = requestResult.response.body<LatestReleaseResponse>()
        val asset = stableRelease.assets
            .find { it.name.endsWith(".apk") }
            ?: return null
        val version = FriendlyVersion(stableRelease.tagName)
        val buildNumber = asset.name
            .removeSurrounding("friendly-${version.string}-", ".apk")
            .toIntOrNull()
            ?.let(BuildNumber::orThrow)
            ?: return null
        return LatestStableRelease(
            version = version,
            buildNumber = buildNumber,
            buildDate = Instant.parse(stableRelease.updatedAt),
            downloadUrl = asset.url,
            fileSize = asset.size,
        )
    }
}

private sealed interface GithubRequestResult {
    data object RequestError : GithubRequestResult
    data class Success(val response: HttpResponse) : GithubRequestResult
}

private suspend fun HttpClient.safeGithubRequest(
    url: String,
    block: HttpRequestBuilder.() -> Unit,
): GithubRequestResult {
    val request = HttpRequestBuilder().apply {
        url(url)
        block()
    }
    val statement = HttpStatement(request, this)
    return try {
        val response = statement.execute()
        when (response.status) {
            InternalServerError -> GithubRequestResult.RequestError
            NotFound -> GithubRequestResult.RequestError
            else -> GithubRequestResult.Success(response)
        }
    } catch (_: Exception) {
        GithubRequestResult.RequestError
    }
}
