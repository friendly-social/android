package friendly.android

import android.content.ClipData
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import friendly.android.OtaState.Nightly
import friendly.android.OtaState.Stable
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format
import kotlin.time.Instant

@JvmInline
value class ShortCommitHash(val string: String)

@JvmInline
value class CommitHash(val string: String) : Comparable<CommitHash> {
    fun short(): ShortCommitHash = ShortCommitHash(string.take(7))

    override fun compareTo(other: CommitHash): Int =
        string.compareTo(other.string)
}

@JvmInline
value class FriendlyVersion(val string: String) {
    fun short(): ShortCommitHash = ShortCommitHash(string.take(7))
}

sealed interface OtaState {
    sealed interface Nightly : OtaState {
        data class Latest(val commitHash: CommitHash) : Nightly

        data class UpdateAvailable(
            val previousCommitHash: CommitHash,
            val nextCommitHash: CommitHash,
            val nextInstant: Instant,
            val downloadUrl: String,
            val fileSize: Long,
            val buildNumber: BuildNumber,
        ) : Nightly
    }

    sealed interface Stable : OtaState {
        data class Latest(val version: FriendlyVersion) : Stable

        data class UpdateAvailable(
            val previousVersion: FriendlyVersion,
            val nextVersion: FriendlyVersion,
            val nextInstant: Instant,
            val downloadUrl: String,
            val fileSize: Long,
            val buildNumber: BuildNumber,
        ) : Stable
    }
}

@Composable
fun OtaCard(
    otaState: OtaState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()

    val clipboard = LocalClipboard.current

    Surface(
        tonalElevation = when (otaState) {
            is Stable.Latest,
            is Nightly.Latest,
            -> 1.dp

            is Nightly.UpdateAvailable,
            is Stable.UpdateAvailable,
            -> 4.dp
        },
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    scope.launch {
                        val entry = ClipEntry(
                            ClipData.newPlainText(
                                "version",
                                versionToCopy(otaState),
                            ),
                        )
                        clipboard.setClipEntry(entry)
                    }
                },
            ),
    ) {
        when (otaState) {
            is Nightly.Latest -> {
                Latest(
                    currentVersion = otaState.commitHash.short().string,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is Nightly.UpdateAvailable -> {
                UpdateAvailable(
                    previousVersion =
                    otaState.previousCommitHash.short().string,
                    nextVersion = otaState.nextCommitHash.short().string,
                    nextDate = otaState.nextInstant.toLocalDate(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is Stable.Latest -> {
                Latest(
                    currentVersion = otaState.version.string,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is Stable.UpdateAvailable -> {
                UpdateAvailable(
                    previousVersion = otaState.previousVersion.string,
                    nextVersion = otaState.nextVersion.string,
                    nextDate = otaState.nextInstant.toLocalDate(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun versionToCopy(otaState: OtaState): String = when (otaState) {
    is Nightly.Latest -> otaState.commitHash.string

    is Nightly.UpdateAvailable -> otaState.previousCommitHash.string

    is Stable.Latest -> otaState.version.string

    is Stable.UpdateAvailable -> otaState.previousVersion.string
}

@Composable
private fun UpdateAvailable(
    previousVersion: String,
    nextVersion: String,
    nextDate: LocalDate,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(
                vertical = 8.dp,
                horizontal = 16.dp,
            ),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_downloading),
            contentDescription = null,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        Column {
            Text(
                text = "Update available",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Tap to download",
                style = MaterialTheme.typography.labelLarge,
            )
        }

        Spacer(Modifier.weight(1f))

        Column(
            horizontalAlignment = Alignment.End,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier,
            ) {
                Text(
                    text = previousVersion,
                    textDecoration = TextDecoration.LineThrough,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward),
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = nextVersion,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Spacer(Modifier.height(4.dp))

            Text(
                text = nextDate.format(LocalDateFormat),
                textDecoration = TextDecoration.Underline,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun Latest(currentVersion: String, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(vertical = 8.dp, horizontal = 16.dp),
    ) {
        Column {
            Text(
                text = "Latest version",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "No update needed",
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Spacer(Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier,
        ) {
            Text(
                text = currentVersion,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
