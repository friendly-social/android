package friendly.android

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonDefaults.SmallContentPadding
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight.Companion.Bold
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlinx.datetime.format
import kotlin.math.roundToInt
import kotlin.time.Instant

sealed interface OtaDownloadingState {
    data class Running(val progress: Float, val fileSize: Long) :
        OtaDownloadingState

    data object Idle : OtaDownloadingState

    data object Done : OtaDownloadingState

    data object Failed : OtaDownloadingState
}

sealed interface OtaScreenUiState {
    data object Loading : OtaScreenUiState

    data object Error : OtaScreenUiState

    data class Idle(val ota: OtaState) : OtaScreenUiState

    data class Downloading(val downloadingState: OtaDownloadingState) :
        OtaScreenUiState
}

@Composable
fun OtaScreen(
    onDismiss: () -> Unit,
    vm: OtaScreenViewModel,
    modifier: Modifier = Modifier,
) {
    val state by vm.state.collectAsState()

    LaunchedEffect(Unit) { vm.load() }

    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
    ) {
        Text(
            text = stringResource(R.string.updates),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Start),
        )
        Spacer(Modifier.height(8.dp))
        AppSourceText(
            appSource = vm.appSource,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .aspectRatio(1f),
        ) {
            when (val state = state) {
                is OtaScreenUiState.Downloading -> {
                    DownloadingState(
                        state = state.downloadingState,
                        onInstall = vm::install,
                        onRestartDownloading = vm::startDownload,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is OtaScreenUiState.Idle -> {
                    OtaState(
                        otaState = state.ota,
                        onRefresh = vm::load,
                        onDownload = vm::startDownload,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is OtaScreenUiState.Loading -> {
                    ContainedLoadingIndicator(
                        modifier = Modifier
                            .size(128.dp)
                            .align(Alignment.Center),
                    )
                }

                is OtaScreenUiState.Error -> {
                    NetworkErrorBox(
                        onRetry = vm::load,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            contentPadding = ButtonDefaults.MediumContentPadding,
            shape = ButtonDefaults.squareShape,
            onClick = onDismiss,
            modifier = Modifier
                .heightIn(ButtonDefaults.MediumContainerHeight)
                .fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.done),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AppSourceText(
    appSource: OtaAppSource,
    modifier: Modifier = Modifier,
) {
    SelectionContainer(modifier = modifier) {
        Text(
            style = MaterialTheme.typography.bodyMedium,
            text = AnnotatedString.fromHtml(
                htmlString = when (appSource) {
                    is OtaAppSource.Nightly -> stringResource(
                        R.string.ota_app_source_nightly_channel_text,
                        appSource.commit.string,
                        appSource.buildNumber.int,
                    )

                    is OtaAppSource.StableRelease -> stringResource(
                        R.string.ota_app_source_stable_channel_text,
                        appSource.version.string,
                        appSource.buildNumber.int,
                    )

                    is OtaAppSource.None -> stringResource(
                        R.string.ota_no_app_source_text,
                    )
                },
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun OtaState(
    otaState: OtaState,
    onRefresh: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        when (otaState) {
            is OtaState.Nightly.Latest -> {
                Box(
                    contentAlignment = Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Text(
                        text = stringResource(R.string.ota_nightly_latest_text),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            is OtaState.Stable.Latest -> {
                Box(
                    contentAlignment = Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Text(
                        text = stringResource(R.string.ota_stable_latest_text),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            is OtaState.Nightly.UpdateAvailable -> {
                UpdateNeeded(
                    updateSize = otaState.fileSize,
                    buildDate = otaState.nextInstant,
                    buildCommit = otaState.nextCommitHash,
                    onRefresh = onRefresh,
                    onDownload = onDownload,
                    modifier = Modifier,
                )
            }

            is OtaState.Stable.UpdateAvailable -> {
                UpdateNeeded(
                    updateSize = otaState.fileSize,
                    buildDate = otaState.nextInstant,
                    onRefresh = onRefresh,
                    onDownload = onDownload,
                    version = otaState.nextVersion,
                    modifier = Modifier,
                )
            }
        }
    }
}

@Composable
private fun DownloadingState(
    state: OtaDownloadingState,
    onInstall: () -> Unit,
    onRestartDownloading: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        when (state) {
            is OtaDownloadingState.Done -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Text(
                        text = stringResource(R.string.ota_download_finished),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            R.string.ota_you_can_install_update,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onInstall) {
                        Text(stringResource(R.string.install))
                    }
                }
            }

            is OtaDownloadingState.Failed, OtaDownloadingState.Idle -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Text(
                        text = stringResource(R.string.ota_download_failure),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onRestartDownloading) {
                        Text(stringResource(R.string.restart))
                    }
                }
            }

            is OtaDownloadingState.Running -> {
                Box(
                    contentAlignment = Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Text(
                        style = MaterialTheme.typography.titleLarge,
                        text = buildAnnotatedString {
                            append(
                                state.progress
                                    .times(100)
                                    .roundToInt()
                                    .toString(),
                            )
                            append("% / ")
                            withStyle(
                                SpanStyle(fontWeight = Bold),
                            ) {
                                append(
                                    "${state.fileSize.bytesAsMb.roundToInt()} MB",
                                )
                            }
                        },
                    )
                    CircularWavyProgressIndicator(
                        waveSpeed = 32.dp,
                        progress = { state.progress },
                        modifier = Modifier.fillMaxSize(0.75f),
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateNeeded(
    updateSize: Long,
    buildDate: Instant,
    onRefresh: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    buildCommit: CommitHash? = null,
    version: FriendlyVersion? = null,
) {
    Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth(),
    ) {
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.ota_new_version_available),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = Bold,
            textAlign = Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = AnnotatedString.fromHtml(
                htmlString = stringResource(
                    R.string.ota_update_size,
                    "${"%.2f".format(updateSize.bytesAsMb)} mb",
                ),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = AnnotatedString.fromHtml(
                htmlString = stringResource(
                    R.string.ota_build_date,
                    buildDate.toLocalDate().format(LocalDateFormat),
                ),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        buildCommit?.short()?.string?.let { string ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = AnnotatedString.fromHtml(
                    htmlString = stringResource(
                        R.string.ota_build_commit,
                        string,
                    ),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        version?.string?.let { string ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = AnnotatedString.fromHtml(
                    htmlString = stringResource(R.string.ota_version, string),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = onRefresh,
            contentPadding = SmallContentPadding,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.check_again))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Icon(
                painter = painterResource(R.drawable.ic_refresh),
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.SmallIconSize),
            )
        }
        Spacer(Modifier.height(4.dp))
        FilledTonalButton(
            onClick = onDownload,
            contentPadding = SmallContentPadding,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.download))
            Spacer(
                Modifier.width(ButtonDefaults.IconSpacing),
            )
            Icon(
                painter = painterResource(
                    R.drawable.ic_deployed_code_update,
                ),
                contentDescription = null,
                modifier = Modifier.size(
                    ButtonDefaults.SmallIconSize,
                ),
            )
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
    }
}

private val Long.bytesAsMb: Float get() = this / 1_000_000f
