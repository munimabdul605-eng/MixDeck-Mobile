package id.mixdeck.app.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppCaptureState(
    val isCapturing: Boolean = false,
    val errorMessage: String? = null
)

object AppCaptureStateHolder {
    private val _state = MutableStateFlow(AppCaptureState())
    val state: StateFlow<AppCaptureState> = _state.asStateFlow()

    fun setCapturing(capturing: Boolean) {
        _state.value = AppCaptureState(isCapturing = capturing, errorMessage = null)
    }

    fun setError(message: String) {
        _state.value = AppCaptureState(isCapturing = false, errorMessage = message)
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }
}
