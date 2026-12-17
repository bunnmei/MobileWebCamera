package space.webkombinat.MobileWebCamera.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import space.webkombinat.MobileWebCamera.service.StreamingService
import space.webkombinat.MobileWebCamera.stream.ScreenCaptureController
import space.webkombinat.MobileWebCamera.util.AccessTokenRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import space.webkombinat.MobileWebCamera.camera.CameraController
import space.webkombinat.MobileWebCamera.camera.CameraUiState
import space.webkombinat.MobileWebCamera.stream.StreamManager
import space.webkombinat.MobileWebCamera.stream.StreamStatus
import space.webkombinat.MobileWebCamera.util.AppMode
import space.webkombinat.MobileWebCamera.util.AppModeRepository
import space.webkombinat.MobileWebCamera.util.ThemeMode
import space.webkombinat.MobileWebCamera.util.ThemeModeRepository
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class CameraViewModel @Inject constructor(
    val camera: CameraController,
    private val streams: StreamManager,
    private val appMode: AppModeRepository,
    private val themes: ThemeModeRepository,
    private val screen: ScreenCaptureController,
    private val access: AccessTokenRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val state: StateFlow<CameraUiState> = camera.state
    val streamStatus: StateFlow<StreamStatus> = streams.status

    val mode: StateFlow<AppMode> = appMode.mode

    val theme: StateFlow<ThemeMode> = themes.mode

    /** 配信元: カメラ / 画面 */
    val source = MutableStateFlow(StreamSource.CAMERA)
    val screenActive: StateFlow<Boolean> = screen.active

    fun startScreen(resultCode: Int, data: Intent) {
        val cfg = state.value.streamConfig
        ContextCompat.startForegroundService(
            context, StreamingService.screenIntent(context, resultCode, data, cfg.fps.upper, cfg.bitrate),
        )
    }

    fun stopScreen() = screen.stop()

    val accessEnabled: StateFlow<Boolean> = access.enabled
    val accessToken: StateFlow<String> = access.token
    fun setAccessEnabled(enabled: Boolean) = access.setEnabled(enabled)
    fun regenerateToken() = access.regenerate()

    fun setTheme(mode: ThemeMode) = themes.set(mode)

    fun setMode(mode: AppMode) {
        // 受信に切り替えるときは配信を止める（カメラとサーバを解放）
        if (mode == AppMode.RECEIVE) {
            if (state.value.streaming) camera.stopStreaming()
            if (screen.active.value) screen.stop()
        }
        appMode.set(mode)
    }

    fun onPermissionGranted() = camera.onPermissionGranted()

    fun toggleStreaming() {
        if (state.value.streaming) camera.stopStreaming() else camera.startStreaming()
    }

    fun refreshAddresses() = streams.refreshAddresses()
}

/** 配信する映像の元 */
enum class StreamSource { CAMERA, SCREEN }
