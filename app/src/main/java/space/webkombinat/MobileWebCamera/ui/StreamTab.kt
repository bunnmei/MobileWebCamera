package space.webkombinat.MobileWebCamera.ui

import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import space.webkombinat.MobileWebCamera.R
import space.webkombinat.MobileWebCamera.camera.CameraController
import space.webkombinat.MobileWebCamera.camera.CameraUiState
import space.webkombinat.MobileWebCamera.camera.RotationMode
import space.webkombinat.MobileWebCamera.stream.StreamStatus
import space.webkombinat.MobileWebCamera.ui.components.ChoiceChips
import space.webkombinat.MobileWebCamera.ui.components.FitText
import space.webkombinat.MobileWebCamera.ui.components.Hint
import space.webkombinat.MobileWebCamera.ui.components.LabeledSlider
import space.webkombinat.MobileWebCamera.ui.components.SectionTitle
import space.webkombinat.MobileWebCamera.util.asString

/** アドレスの取り直し間隔。テザリングの付け直しで IP が変わるため */
private const val ADDRESS_REFRESH_MS = 3000L

@Composable
internal fun StreamTab(state: CameraUiState, stream: StreamStatus, vm: CameraViewModel) {
    val cam = vm.camera
    Spacer(Modifier.height(8.dp))
    val context = LocalContext.current
    fun localNetworkGranted() = Build.VERSION.SDK_INT < 37 ||
        ContextCompat.checkSelfPermission(context, LOCAL_NETWORK_PERMISSION) == PackageManager.PERMISSION_GRANTED
    var localNetworkOk by remember { mutableStateOf(localNetworkGranted()) }
    val source by vm.source.collectAsStateWithLifecycle()
    val screenLive by vm.screenActive.collectAsStateWithLifecycle()
    val accessEnabled by vm.accessEnabled.collectAsStateWithLifecycle()
    val accessToken by vm.accessToken.collectAsStateWithLifecycle()
    val live = state.streaming || screenLive
    val projectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == Activity.RESULT_OK && data != null) vm.startScreen(r.resultCode, data)
    }
    fun startStreaming() {
        if (source == StreamSource.SCREEN) {
            projectionLauncher.launch(
                context.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()
            )
        } else {
            vm.toggleStreaming()
        }
    }
    val localNetworkLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        localNetworkOk = granted
        if (granted && !live) startStreaming()
    }

    SourceSelector(source, enabled = !live) { vm.source.value = it }
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = {
            when {
                state.streaming -> vm.toggleStreaming()
                screenLive -> vm.stopScreen()
                // 権限が無いと OS が PC からの接続を遮断するため、配信開始前に確認する
                !localNetworkGranted() -> localNetworkLauncher.launch(LOCAL_NETWORK_PERMISSION)
                else -> startStreaming()
            }
        },
        modifier = Modifier.fillMaxWidth(),
        colors = if (live) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
        else ButtonDefaults.buttonColors(),
    ) { Text(stringResource(if (live) R.string.stream_stop else R.string.stream_start)) }
    stream.error?.let { Text(it.asString(), color = MaterialTheme.colorScheme.error) }
    if (!localNetworkOk) ErrorText(stringResource(R.string.local_network_denied))

    if (live) {
        Hint(stringResource(R.string.stream_clients, stream.tsClients, stream.encoderSize ?: ""))
    }

    LaunchedEffect(Unit) {
        while (true) {
            vm.refreshAddresses()
            delay(ADDRESS_REFRESH_MS)
        }
    }
    AddressList(stream, accessEnabled, accessToken)

    if (source == StreamSource.SCREEN) {
        BitrateSlider(state, cam)
        Hint(stringResource(R.string.screen_hint))
        return
    }
    CameraStreamSettings(state, cam)
}

@Composable
private fun ErrorText(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun SourceSelector(source: StreamSource, enabled: Boolean, onSelect: (StreamSource) -> Unit) {
    SectionTitle(stringResource(R.string.source_title))
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        StreamSource.entries.forEachIndexed { i, s ->
            SegmentedButton(
                selected = source == s,
                onClick = { onSelect(s) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(i, StreamSource.entries.size),
                icon = {},
                label = { Text(stringResource(if (s == StreamSource.CAMERA) R.string.source_camera else R.string.source_screen)) },
            )
        }
    }
}

@Composable
private fun AddressList(stream: StreamStatus, accessEnabled: Boolean, accessToken: String) {
    SectionTitle(stringResource(R.string.section_addresses))
    if (stream.addresses.isEmpty()) ErrorText(stringResource(R.string.no_network))
    stream.addresses.forEach { addr ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            AssistChip(onClick = {}, label = { Text(addr.kind.label) }, modifier = Modifier.width(80.dp))
            Spacer(Modifier.width(8.dp))
            SelectionContainer(Modifier.weight(1f)) {
                // 縦画面のパネルは幅が狭いので文字を縮める。キー付き URL は長いので 2 行まで折り返す
                FitText(
                    if (accessEnabled) "http://${addr.ip}:${stream.tsPort}/?key=$accessToken"
                    else "tcp://${addr.ip}:${stream.tsPort}",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                    minFontSize = 10.sp,
                    maxLines = 2,
                )
            }
        }
    }
    Hint(stringResource(if (accessEnabled) R.string.obs_hint_key else R.string.obs_hint))
}

/** カメラ配信のときだけ出す設定（解像度・fps・向き・ビットレート） */
@Composable
private fun CameraStreamSettings(state: CameraUiState, cam: CameraController) {
    val caps = state.caps ?: return
    ChoiceChips(
        title = stringResource(R.string.resolution_title),
        options = caps.streamSizes,
        selected = state.streamConfig.size,
        label = { "${it.width}x${it.height}" },
        onSelect = cam::setStreamSize,
    )
    ChoiceChips(
        title = stringResource(R.string.fps_title),
        options = caps.fpsRanges,
        selected = state.streamConfig.fps,
        label = { if (it.lower == it.upper) "${it.upper}fps" else "${it.lower}-${it.upper}" },
        onSelect = cam::setFps,
    )
    OrientationSelector(state, cam)
    BitrateSlider(state, cam)
    OutlinedButton(onClick = cam::requestKeyFrame) { Text(stringResource(R.string.request_keyframe)) }
}

@Composable
private fun OrientationSelector(state: CameraUiState, cam: CameraController) {
    SectionTitle(stringResource(R.string.orientation_title))
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        RotationMode.entries.forEachIndexed { i, mode ->
            SegmentedButton(
                selected = state.streamConfig.rotationMode == mode,
                onClick = { cam.setRotationMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(i, RotationMode.entries.size),
                icon = {}, // チェックマーク分の幅を文字に回す
                label = {
                    // 1 行に収まる短い表記にして全ボタンの高さを揃える（正式名は下の説明に表示）。
                    // 言語によって長さが違うので、収まらない場合は文字を縮める
                    FitText(
                        stringResource(mode.shortLabel),
                        style = MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center),
                        minFontSize = 9.sp,
                    )
                },
            )
        }
    }
    val holding = stringResource(RotationMode.holdingLabel(state.effectiveHolding))
    Hint(
        if (state.streamConfig.rotationMode == RotationMode.AUTO) stringResource(R.string.holding_detected, holding)
        else stringResource(R.string.holding_fixed, holding)
    )
    Hint(
        stringResource(
            R.string.orientation_explain,
            stringResource(RotationMode.LANDSCAPE_RIGHT_UP.shortLabel),
            stringResource(RotationMode.LANDSCAPE_RIGHT_UP.label),
            stringResource(RotationMode.LANDSCAPE_LEFT_UP.shortLabel),
            stringResource(RotationMode.LANDSCAPE_LEFT_UP.label),
        )
    )
}

@Composable
private fun BitrateSlider(state: CameraUiState, cam: CameraController) {
    val mbps = state.streamConfig.bitrate / 1_000_000f
    LabeledSlider(
        stringResource(R.string.bitrate), "%.1f Mbps".format(mbps), mbps, 1f..50f,
        onChange = { cam.setBitrate((it * 1_000_000).toInt()) },
    )
}
