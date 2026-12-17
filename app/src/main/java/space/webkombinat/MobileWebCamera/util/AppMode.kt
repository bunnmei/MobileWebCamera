package space.webkombinat.MobileWebCamera.util

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** 映像配信（カメラ）か映像受信か */
enum class AppMode { SEND, RECEIVE }

/** 選択中のモードを保持し、次回起動時にも復元する。 */
@Singleton
class AppModeRepository @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("app_mode", Context.MODE_PRIVATE)

    private val _mode = MutableStateFlow(
        prefs.getString(KEY, null)?.let { runCatching { AppMode.valueOf(it) }.getOrNull() } ?: AppMode.SEND
    )
    val mode: StateFlow<AppMode> = _mode.asStateFlow()

    fun set(mode: AppMode) {
        _mode.value = mode
        prefs.edit { putString(KEY, mode.name) }
    }

    private companion object {
        const val KEY = "mode"
    }
}
