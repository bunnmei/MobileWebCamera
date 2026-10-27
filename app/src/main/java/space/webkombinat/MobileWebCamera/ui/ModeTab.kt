package space.webkombinat.MobileWebCamera.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import space.webkombinat.MobileWebCamera.R
import space.webkombinat.MobileWebCamera.ui.components.SectionTitle
import space.webkombinat.MobileWebCamera.util.AppMode

@StringRes
private fun AppMode.title() = if (this == AppMode.SEND) R.string.mode_send else R.string.mode_receive

@StringRes
private fun AppMode.description() = if (this == AppMode.SEND) R.string.mode_send_desc else R.string.mode_receive_desc

/** ラジオボタン付きの選択行（モード / テーマで共通） */
@Composable
fun RadioRow(selected: Boolean, title: String, description: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** 設定パネルの「モード」タブ。映像配信 / 映像受信を切り替える。 */
@Composable
fun ModeTab(mode: AppMode, onSelect: (AppMode) -> Unit) {
    Column {
        SectionTitle(stringResource(R.string.tab_mode))
        AppMode.entries.forEach { m ->
            RadioRow(m == mode, stringResource(m.title()), stringResource(m.description())) { onSelect(m) }
        }
    }
}
