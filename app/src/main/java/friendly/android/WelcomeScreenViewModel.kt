package friendly.android

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted.Companion.Eagerly
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class WelcomeScreenViewModel(private val otaClient: OtaClient) : ViewModel() {
    private val _otaState = MutableStateFlow(WelcomeScreenOtaState(true, null))

    val otaState: StateFlow<WelcomeScreenOtaState> = _otaState
        .stateIn(
            scope = viewModelScope,
            started = Eagerly,
            initialValue = WelcomeScreenOtaState(true, null),
        )

    init {
        viewModelScope.launch {
            val otaState = otaClient.state()
            _otaState.update { it.copy(ota = otaState) }
        }
    }
}
