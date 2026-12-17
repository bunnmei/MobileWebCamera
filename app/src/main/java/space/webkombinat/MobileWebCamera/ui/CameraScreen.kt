package space.webkombinat.MobileWebCamera.ui

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.webkombinat.MobileWebCamera.R
import space.webkombinat.MobileWebCamera.camera.CameraUiState
import space.webkombinat.MobileWebCamera.camera.RotationMode
import space.webkombinat.MobileWebCamera.stream.StreamStatus

@Composable
fun CameraScreen(vm: CameraViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val stream by vm.streamStatus.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val permissions = remember {
        buildList {
            add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= 37) add(LOCAL_NETWORK_PERMISSION)
        }.toTypedArray()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.CAMERA] == true) vm.onPermissionGranted()
    }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) vm.onPermissionGranted() else launcher.launch(permissions)
    }

    // 映像の向きを固定したときだけ画面もその向きに固定する。自動なら端末の向きに合わせて回転
    val activity = LocalActivity.current
    val rotationMode = state.streamConfig.rotationMode
    LaunchedEffect(activity, rotationMode) {
        activity?.requestedOrientation = rotationMode.screenOrientation()
    }

    val displayRotation = rememberDisplayRotation()
    val content: @Composable (Modifier) -> Unit = { modifier ->
        if (!state.hasPermission) {
            Box(modifier, contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.permission_camera_required), color = Color.White)
                    Button(onClick = { launcher.launch(permissions) }) { Text(stringResource(R.string.permission_grant)) }
                }
            }
        } else {
            PreviewArea(modifier, state, stream, vm, displayRotation)
        }
    }

    if (LocalConfiguration.current.orientation != Configuration.ORIENTATION_PORTRAIT) {
        // 横画面: 左にプレビュー、右に設定パネルを常に表示
        Row(Modifier.fillMaxSize().background(Color.Black)) {
            content(Modifier.weight(1f).fillMaxHeight())
            ControlPanel(
                modifier = Modifier.width(PANEL_WIDTH).fillMaxHeight(),
                state = state,
                stream = stream,
                vm = vm,
            )
        }
    } else {
        PortraitLayout(state, stream, vm, content)
    }
}

/** 縦画面: プレビューを全面に表示し、設定パネルは右上のメニューボタンで開閉する */
@Composable
private fun PortraitLayout(
    state: CameraUiState,
    stream: StreamStatus,
    vm: CameraViewModel,
    content: @Composable (Modifier) -> Unit,
) {
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = panelOpen) { panelOpen = false }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val panelWidth = minOf(PANEL_WIDTH, maxWidth * 0.88f)
        content(Modifier.fillMaxSize())

        AnimatedVisibility(visible = panelOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color(0x66000000))
                    .pointerInput(Unit) { detectTapGestures { panelOpen = false } }
            )
        }
        AnimatedVisibility(
            visible = panelOpen,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
        ) {
            ControlPanel(
                modifier = Modifier.width(panelWidth).fillMaxHeight(),
                state = state,
                stream = stream,
                vm = vm,
            )
        }

        // 開いているときはパネルの左隣に「閉じる」を出す（パネルのタブに重ならないように）
        val buttonEnd by animateDpAsState(if (panelOpen) panelWidth + 4.dp else 0.dp, label = "menuButton")
        IconButton(
            onClick = { panelOpen = !panelOpen },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(top = 8.dp, end = 8.dp + buttonEnd)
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

private fun RotationMode.screenOrientation(): Int = when (this) {
    // 回転ロックに関係なく端末の向きに追従する（配信映像の自動回転と同じ動き）
    RotationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_SENSOR
    RotationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    // 反時計回りに倒す（右側面が上）= 画面の回転 90°
    RotationMode.LANDSCAPE_RIGHT_UP -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    RotationMode.LANDSCAPE_LEFT_UP -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
}

private val PANEL_WIDTH = 400.dp

/** Android 17+ で PC からの接続（LAN / USB テザリング）を受けるための実行時権限 */
const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
