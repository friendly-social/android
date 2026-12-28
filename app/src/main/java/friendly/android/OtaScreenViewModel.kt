package friendly.android

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class OtaScreenVmState(
    val isLoading: Boolean = true,
    val isDownloading: Boolean = true,
    val isError: Boolean = false,
    val otaState: OtaState? = null,
    val downloadingState: OtaDownloadingState? = null,
) {
    fun toUiState(): OtaScreenUiState {
        if (isLoading) {
            return OtaScreenUiState.Loading
        }
        if (isError) {
            return OtaScreenUiState.Error
        }
        if (isDownloading && downloadingState != null) {
            return OtaScreenUiState.Downloading(
                downloadingState = downloadingState,
            )
        }
        if (otaState != null) {
            return OtaScreenUiState.Idle(ota = otaState)
        }
        error("Undefined state")
    }
}

class OtaScreenViewModel(
    val appSource: OtaAppSource,
    private val workManager: WorkManager,
    private val otaClient: OtaClient,
) : ViewModel() {
    private val _state = MutableStateFlow(OtaScreenVmState())

    val state = _state
        .map(OtaScreenVmState::toUiState)
        .stateIn(viewModelScope, Eagerly, Loading)

    fun load() {
        _state.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val otaState = otaClient.state()
            if (otaState == null) {
                _state.update { it.copy(isLoading = false, isError = true) }
            } else {
                _state.update {
                    it.copy(
                        otaState = otaState,
                        isError = false,
                        isLoading = false,
                    )
                }
            }
        }
    }

    fun startDownload() {
        val otaState = _state.value.otaState ?: return
        when (otaState) {
            is OtaState.Nightly.Latest,
            is OtaState.Stable.Latest,
            -> return

            is OtaState.Nightly.UpdateAvailable -> {
                otaClient.enqueueDownload(
                    buildNumber = otaState.buildNumber,
                    downloadUrl = otaState.downloadUrl,
                    fileSize = otaState.fileSize,
                )
            }

            is OtaState.Stable.UpdateAvailable -> {
                otaClient.enqueueDownload(
                    buildNumber = otaState.buildNumber,
                    downloadUrl = otaState.downloadUrl,
                    fileSize = otaState.fileSize,
                )
            }
        }
        observeProgress()
    }

    private var observeJob: Job? = null

    private fun observeProgress() {
        val pendingUpdate = _state.value.otaState?.pendingUpdate() ?: return
        val buildNumber = pendingUpdate.buildNumber
        val workName = OtaDownloadWorker.workName(buildNumber)
        _state.update { it.copy(isDownloading = true) }
        observeJob = viewModelScope.launch {
            workManager.getWorkInfosForUniqueWorkFlow(workName)
                .mapNotNull { it.firstOrNull() }
                .map { it }
                .distinctUntilChanged()
                .collect { workInfo ->
                    val newState: OtaDownloadingState =
                        when (workInfo.state) {
                            SUCCEEDED -> Done

                            CANCELLED, FAILED -> Failed

                            else -> {
                                val progress = workInfo.progress.getFloat(
                                    key = OtaDownloadWorker.KeyProgress,
                                    defaultValue = 0f,
                                )
                                OtaDownloadingState.Running(
                                    progress = progress,
                                    fileSize = pendingUpdate.updateFileSize,
                                )
                            }
                        }
                    _state.update { it.copy(downloadingState = newState) }
                }
        }
    }

    fun install() {
        val pendingUpdate = _state.value.otaState?.pendingUpdate() ?: return
        otaClient.startInstallation(pendingUpdate.buildNumber)
    }
}

data class PendingUpdate(
    val updateFileSize: Long,
    val buildNumber: BuildNumber,
    val downloadUrl: String,
)

private fun OtaState.pendingUpdate(): PendingUpdate? = when (this) {
    is OtaState.Nightly.Latest -> null

    is OtaState.Stable.Latest -> null

    is OtaState.Stable.UpdateAvailable -> {
        PendingUpdate(
            updateFileSize = this.fileSize,
            buildNumber = this.buildNumber,
            downloadUrl = this.downloadUrl,
        )
    }

    is OtaState.Nightly.UpdateAvailable -> {
        PendingUpdate(
            updateFileSize = this.fileSize,
            buildNumber = this.buildNumber,
            downloadUrl = this.downloadUrl,
        )
    }
}
