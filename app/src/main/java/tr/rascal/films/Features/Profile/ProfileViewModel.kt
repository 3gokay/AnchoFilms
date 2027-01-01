package tr.rascal.films.Features.Profile

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tr.rascal.films.Core.Storage.LocalPreferences
import tr.rascal.films.Core.Stream.LocalStreamProxyServer

@Immutable
data class ProfileUiState(
    val useOnDeviceProxy: Boolean = true,
    val proxyPort: Int = 0,
    val isDark: Boolean = true,
    val subtitleScale: Float = 1.0f,
    val playbackSpeed: Float = 1.0f,
)

class ProfileViewModel(
    val prefs: LocalPreferences,
    val proxy: LocalStreamProxyServer,
) : ViewModel() {

    private val _state = MutableStateFlow(
        ProfileUiState(
            useOnDeviceProxy = true,
            proxyPort = proxy.GetPort(),
            isDark = prefs.GetDarkTheme(),
            subtitleScale = prefs.GetSubtitleScale(),
            playbackSpeed = prefs.GetPlaybackSpeed(),
        ),
    )
    val State: StateFlow<ProfileUiState> = _state.asStateFlow()

    init {
        if (!proxy.IsRunning()) {
            RestartLocalProxy()
        }
    }

    fun SetDarkTheme(dark: Boolean) {
        prefs.SetDarkTheme(dark)
        _state.update { it.copy(isDark = dark) }
    }

    fun SetSubtitleScale(scale: Float) {
        val clamped = scale.coerceIn(0.5f, 2.5f)
        prefs.SetSubtitleScale(clamped)
        _state.update { it.copy(subtitleScale = clamped) }
    }

    fun SetPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 3.0f)
        prefs.SetPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    fun RestartLocalProxy() {
        viewModelScope.launch {
            val port = withContext(Dispatchers.IO) {
                runCatching {
                    proxy.Stop()
                    proxy.Start()
                }.getOrDefault(0)
            }
            _state.update { it.copy(proxyPort = port) }
        }
    }
}
