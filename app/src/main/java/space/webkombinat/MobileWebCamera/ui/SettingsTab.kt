package space.webkombinat.MobileWebCamera.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import space.webkombinat.MobileWebCamera.ui.components.Hint
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import space.webkombinat.MobileWebCamera.R
import space.webkombinat.MobileWebCamera.ui.components.SectionTitle
import space.webkombinat.MobileWebCamera.util.ThemeMode

@StringRes
private fun ThemeMode.title() = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

/** 設定パネルの「設定」タブ。テーマ（システム / ライト / ダーク）を選ぶ。 */
@Composable
fun SettingsTab(theme: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    Column {
        SectionTitle(stringResource(R.string.settings_theme))
        ThemeMode.entries.forEach { m ->
            RadioRow(m == theme, stringResource(m.title())) { onSelect(m) }
        }
    }
}

/** 接続制限（トークン）の設定。配信側のみ。 */
@Composable
fun AccessSection(
    enabled: Boolean,
    token: String,
    onEnabledChange: (Boolean) -> Unit,
    onRegenerate: () -> Unit,
) {
    Column {
        SectionTitle(stringResource(R.string.access_title))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.access_enable), Modifier.weight(1f))
            Switch(checked = enabled, onCheckedChange = onEnabledChange)
        }
        if (enabled) {
            Text(stringResource(R.string.access_key), style = MaterialTheme.typography.labelMedium)
            SelectionContainer {
                Text(token, style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace))
            }
            OutlinedButton(onClick = onRegenerate) { Text(stringResource(R.string.access_regenerate)) }
        }
        Hint(stringResource(if (enabled) R.string.access_hint_on else R.string.access_hint_off))
    }
}
