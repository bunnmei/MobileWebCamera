package space.webkombinat.MobileWebCamera.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.webkombinat.MobileWebCamera.R
import space.webkombinat.MobileWebCamera.camera.CameraUiState
import space.webkombinat.MobileWebCamera.camera.ControlGroup
import space.webkombinat.MobileWebCamera.stream.StreamStatus
import space.webkombinat.MobileWebCamera.ui.components.Hint
import space.webkombinat.MobileWebCamera.ui.components.SectionTitle

// 各タブの中身: 配信 = StreamTab.kt、カメラ系 = CameraTabs.kt、設定 = SettingsTab.kt
private enum class PanelTab(@StringRes val title: Int) {
    STREAM(R.string.tab_stream),
    MODE(R.string.tab_mode),
    SETTINGS(R.string.tab_settings),
    LENS(R.string.tab_lens),
    FOCUS(R.string.tab_focus),
    EXPOSURE(R.string.tab_exposure),
    COLOR(R.string.tab_color),
    IMAGE(R.string.tab_image),
    ADVANCED(R.string.tab_advanced),
}

@Composable
fun ControlPanel(modifier: Modifier, state: CameraUiState, stream: StreamStatus, vm: CameraViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableStateOf(SettingsPage.NONE) }
    // Surface で包んで LocalContentColor を設定する（無いと色未指定の Text が黒になる）
    Surface(modifier, color = MaterialTheme.colorScheme.surface) {
    Column(Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
            PanelTab.entries.forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i; page = SettingsPage.NONE }, text = { Text(stringResource(t.title)) })
            }
        }
        val caps = state.caps
        val current = PanelTab.entries[tab]
        if (current == PanelTab.SETTINGS && page != SettingsPage.NONE) {
            SubPageHeader(stringResource(page.title)) { page = SettingsPage.NONE }
            if (page == SettingsPage.INFO) {
                InfoTab(state)
            } else {
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                    AboutTab()
                    Spacer(Modifier.height(24.dp))
                }
            }
            return@Column
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)
        ) {
            when {
                current == PanelTab.STREAM -> StreamTab(state, stream, vm)
                current == PanelTab.SETTINGS -> {
                    val theme by vm.theme.collectAsStateWithLifecycle()
                    SettingsTab(theme, vm::setTheme)
                    val enabled by vm.accessEnabled.collectAsStateWithLifecycle()
                    val token by vm.accessToken.collectAsStateWithLifecycle()
                    AccessSection(enabled, token, vm::setAccessEnabled, vm::regenerateToken)
                    SettingsMenu(SettingsPage.entries.filter { it != SettingsPage.NONE }) { page = it }
                }
                current == PanelTab.MODE -> {
                    val mode by vm.mode.collectAsStateWithLifecycle()
                    ModeTab(mode, vm::setMode)
                }
                caps == null -> Hint(stringResource(R.string.camera_preparing))
                else -> {
                    val cam = vm.camera
                    when (current) {
                        PanelTab.LENS -> LensTab(state, caps, cam)
                        PanelTab.FOCUS -> FocusTab(state, caps, cam)
                        PanelTab.EXPOSURE -> ExposureTab(state, caps, cam)
                        PanelTab.COLOR -> ColorTab(state, caps, cam)
                        PanelTab.IMAGE -> EnumGroup(state, caps, cam, ControlGroup.IMAGE)
                        PanelTab.ADVANCED -> AdvancedTab(state, caps, cam)
                        PanelTab.STREAM, PanelTab.MODE, PanelTab.SETTINGS -> Unit
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    }
}

// ------------------------------------------------------------------ 情報

@Composable
private fun InfoTab(state: CameraUiState) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        item { SectionTitle("CameraCharacteristics (${state.characteristics.size} keys)") }
        items(state.characteristics, key = { it.first }) { (k, v) ->
            Column(Modifier.padding(vertical = 4.dp)) {
                Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                SelectionContainer {
                    Text(v.take(2000), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
            HorizontalDivider()
        }
    }
}
