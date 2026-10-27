package space.webkombinat.MobileWebCamera.util

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** 画面のテーマ。SYSTEM は端末のダーク設定に従う */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 選択中のテーマを保持し、次回起動時にも復元する。 */
@Singleton
class ThemeModeRepository @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("app_theme", Context.MODE_PRIVATE)

    private val _mode = MutableStateFlow(
        prefs.getString(KEY, null)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
    )
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    fun set(mode: ThemeMode) {
        _mode.value = mode
        prefs.edit().putString(KEY, mode.name).apply()
    }

    private companion object {
        const val KEY = "theme"
    }
}
