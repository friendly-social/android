package friendly.android

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import friendly.sdk.FriendlyActivityClient.NewUnreadsResult.Some
import friendly.sdk.FriendlyClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AppViewModel(
    private val client: FriendlyClient,
    private val authStorage: AuthStorage,
) : ViewModel() {
    private val _hasNewActivity = MutableStateFlow(false)
    val hasNewActivity = _hasNewActivity.asStateFlow()

    init {
        refreshActivity()
    }

    fun refreshActivity() {
        viewModelScope.launch {
            val auth = authStorage.getAuthOrNull()
            _hasNewActivity.value = when (auth) {
                null -> false

                else -> {
                    client.activity.newUnreads(auth) is Some
                }
            }
        }
    }

    fun setActivityRead() {
        _hasNewActivity.update { false }
    }
}
