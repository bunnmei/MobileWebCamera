package space.webkombinat.MobileWebCamera

import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import dagger.hilt.android.AndroidEntryPoint
import space.webkombinat.MobileWebCamera.receiver.ReceiverHost
import space.webkombinat.MobileWebCamera.ui.CameraScreen
import space.webkombinat.MobileWebCamera.ui.theme.MobileWebCameraTheme
import space.webkombinat.MobileWebCamera.util.AppMode
import space.webkombinat.MobileWebCamera.util.AppModeRepository
import space.webkombinat.MobileWebCamera.util.ThemeModeRepository
import space.webkombinat.MobileWebCamera.util.isDark
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var appMode: AppModeRepository
    @Inject lateinit var themeRepo: ThemeModeRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Compose が描画されるまでの一瞬、白い背景が見えないように先にテーマ色を敷く
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val startDark = themeRepo.mode.value.isDark(systemDark)
        window.setBackgroundDrawable((if (startDark) 0xFF141218.toInt() else 0xFFFEF7FF.toInt()).toDrawable())
        setContent {
            val theme by themeRepo.mode.collectAsState()
            val dark = theme.isDark(isSystemInDarkTheme())
            MobileWebCameraTheme(darkTheme = dark) {
                // バーの背後（ウィンドウ背景）とバーの色をテーマの背景色にそろえ、アイコン色もテーマに合わせる
                val bg = MaterialTheme.colorScheme.background.toArgb()
                DisposableEffect(bg, dark) {
                    window.setBackgroundDrawable(bg.toDrawable())
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(bg, bg) { dark },
                        navigationBarStyle = SystemBarStyle.auto(bg, bg) { dark },
                    )
                    onDispose {}
                }
                // システムバーの領域は避けて表示する（UI がステータスバーに食い込まない）
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
                        val mode by appMode.mode.collectAsState()
                        when (mode) {
                            AppMode.SEND -> CameraScreen()
                            AppMode.RECEIVE -> ReceiverHost()
                        }
                    }
                }
            }
        }
    }
}
