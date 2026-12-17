package space.webkombinat.MobileWebCamera.receiver

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.webkombinat.MobileWebCamera.R
import space.webkombinat.MobileWebCamera.ui.AboutTab
import space.webkombinat.MobileWebCamera.ui.ModeTab
import space.webkombinat.MobileWebCamera.ui.SettingsMenu
import space.webkombinat.MobileWebCamera.ui.SettingsPage
import space.webkombinat.MobileWebCamera.ui.SettingsTab
import space.webkombinat.MobileWebCamera.ui.SubPageHeader

/** 受信モードの画面。右上のメニューから「モード」タブ（配信への切替）と「情報」タブを開ける。 */
@Composable
fun ReceiverHost(vm: ReceiverViewModel = hiltViewModel()) {
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    val mode by vm.mode.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    BackHandler(enabled = panelOpen) { panelOpen = false }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Box(Modifier.fillMaxSize()) {
        ReceiverScreen(vm)

        if (panelOpen) {
            Box(
                Modifier.fillMaxSize().background(Color(0x66000000))
                    .pointerInput(Unit) { detectTapGestures { panelOpen = false } }
            )
            Surface(
                Modifier.align(Alignment.CenterEnd).width(360.dp).fillMaxHeight(),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(Modifier.statusBarsPadding()) {
                    if (aboutOpen) {
                        SubPageHeader(stringResource(R.string.tab_about)) { aboutOpen = false }
                    } else PrimaryTabRow(selectedTabIndex = tab) {
                        Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.tab_mode)) })
                        Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.tab_settings)) })
                    }
                    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                        if (aboutOpen) {
                            AboutTab()
                        } else if (tab == 0) {
                            ModeTab(mode, vm::setMode)
                        } else {
                            SettingsTab(theme, vm::setTheme)
                            SettingsMenu(listOf(SettingsPage.ABOUT)) { aboutOpen = true }
                        }
                    }
                }
            }
        }

        IconButton(
            onClick = { panelOpen = !panelOpen },
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)
                .background(Color(0x99000000), CircleShape),
        ) {
            Icon(
                painterResource(if (panelOpen) R.drawable.ic_close else R.drawable.ic_menu),
                contentDescription = stringResource(if (panelOpen) R.string.menu_close else R.string.menu_open),
                tint = Color.White,
            )
        }
    }
    }
}
