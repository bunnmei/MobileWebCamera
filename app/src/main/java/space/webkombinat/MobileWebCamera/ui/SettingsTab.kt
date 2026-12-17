package space.webkombinat.MobileWebCamera.ui

import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.unit.dp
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

/** 設定タブから開く下位画面 */
enum class SettingsPage(@StringRes val title: Int) {
    NONE(R.string.tab_settings),
    INFO(R.string.tab_info),
    ABOUT(R.string.tab_about),
}

/** 下位画面への入口（タップで開く行） */
@Composable
fun SettingsMenu(pages: List<SettingsPage>, onOpen: (SettingsPage) -> Unit) {
    Column {
        HorizontalDivider(Modifier.padding(top = 12.dp))
        pages.forEach { p ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(p) }.padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(p.title), Modifier.weight(1f))
                Text("›", style = MaterialTheme.typography.titleLarge)
            }
            HorizontalDivider()
        }
    }
}

/** 下位画面の見出し。タップまたは戻るキーで設定一覧へ戻る */
@Composable
fun SubPageHeader(title: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column {
        Text(
            "‹  $title",
            Modifier.fillMaxWidth().clickable(onClick = onBack).padding(horizontal = 12.dp, vertical = 14.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        HorizontalDivider()
    }
}
