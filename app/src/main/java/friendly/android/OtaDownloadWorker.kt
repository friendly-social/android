package friendly.android

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.util.network.UnresolvedAddressException
import io.ktor.utils.io.exhausted
import io.ktor.utils.io.readBuffer
import kotlinx.io.IOException
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

fun Context.createOtaApkPath(buildNumber: BuildNumber): Path =
    Path(cacheDir.path, "friendly-${buildNumber.int}.apk")

class OtaDownloadWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {
    companion object {
        const val KeyUrl = "URL"
        const val KeyFileSize = "FILE_SIZE"
        const val KeyBuildNumber = "BUILD_NUMBER"
        const val KeyProgress = "PROGRESS"

        private val ktorClient = HttpClient(CIO) {
            install(HttpTimeout) {
                requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 30_000
            }
        }

        fun workName(buildNumber: BuildNumber): String =
            "ota_download_${buildNumber.int}"
    }

    override suspend fun doWork(): Result {
        if (runAttemptCount > 5) return Result.failure()

        val url: String = inputData.getString(KeyUrl)
            ?: return Result.failure()
        val buildNumber: BuildNumber = inputData
            .getInt(KeyBuildNumber, -1)
            .let(BuildNumber::orThrow)

        val fileSize = inputData
            .getLong(KeyFileSize, -1L)
            .takeIf { it > 0 }

        val finalFilePath = applicationContext.createOtaApkPath(buildNumber)
        val tmpPath = Path("$finalFilePath.part")

        if (SystemFileSystem.exists(finalFilePath)) return Result.success()

        return try {
            ktorClient.prepareGet(url).execute { response ->
                if (!response.status.isSuccess()) return@execute Result.retry()

                response.contentLength()?.takeIf { it > 0 }
                fun fraction(done: Long) = fileSize
                    ?.let { done.toFloat() / it } ?: -1f

                val channel = response.bodyAsChannel()
                var done = 0L
                val chunkSize = 64 * 1024L

                SystemFileSystem
                    .sink(tmpPath)
                    .buffered()
                    .use { sink ->
                        while (!channel.exhausted()) {
                            val read = channel
                                .readBuffer(chunkSize)
                                .transferTo(sink)
                            done += read
                            val progressData = workDataOf(
                                KeyProgress to fraction(done),
                            )
                            setProgress(progressData)
                        }
                    }

                if (fileSize != null && done != fileSize) {
                    return@execute Result.retry()
                }

                SystemFileSystem.atomicMove(
                    source = tmpPath,
                    destination = finalFilePath,
                )
                Result.success()
            }
        } catch (_: IOException) {
            return Result.retry()
        } catch (_: UnresolvedAddressException) {
            return Result.retry()
        }
    }
}
