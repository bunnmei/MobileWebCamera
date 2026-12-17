package space.webkombinat.MobileWebCamera.ui

import android.hardware.camera2.CameraMetadata
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Surface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import space.webkombinat.MobileWebCamera.R
import space.webkombinat.MobileWebCamera.camera.CameraUiState
import space.webkombinat.MobileWebCamera.camera.MeteringMath
import space.webkombinat.MobileWebCamera.stream.StreamStatus
import space.webkombinat.MobileWebCamera.ui.components.CameraPreview
import space.webkombinat.MobileWebCamera.ui.components.formatFocus
import space.webkombinat.MobileWebCamera.ui.components.formatShutter
import space.webkombinat.MobileWebCamera.util.asString
import kotlin.math.abs
import kotlin.math.roundToInt

/** カメラのプレビューと、その上に重ねる状態表示・タップ AF・レンズ/ズームのクイック切替 */
@Composable
internal fun PreviewArea(
    modifier: Modifier,
    state: CameraUiState,
    stream: StreamStatus,
    vm: CameraViewModel,
    displayRotation: Int,
) {
    val caps = state.caps
    val lens = state.currentLens
    val buffer = state.previewSize
    val rel = if (caps != null && lens != null) {
        MeteringMath.relativeRotation(caps.sensorOrientation, displayRotation, lens.facing == CameraMetadata.LENS_FACING_FRONT)
    } else 0
    val aspect = when {
        buffer == null -> 16f / 9f
        rel % 180 == 90 -> buffer.height.toFloat() / buffer.width
        else -> buffer.width.toFloat() / buffer.height
    }
    var focusMark by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(focusMark) {
        if (focusMark != null) {
            delay(1500)
            focusMark = null
        }
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.aspectRatio(aspect)) {
            CameraPreview(
                bufferSize = buffer,
                onSurfaceReady = { s, size -> vm.camera.setPreviewSurface(s, size) },
                onSurfaceDestroyed = { vm.camera.setPreviewSurface(null, null) },
            )
            // タップでピント・露出を合わせる
            Box(
                Modifier.fillMaxSize().pointerInput(displayRotation) {
                    detectTapGestures(
                        onTap = { o ->
                            focusMark = o
                            vm.camera.tapToFocus(o.x / size.width, o.y / size.height, displayRotation)
                        },
                        onLongPress = {
                            focusMark = null
                            vm.camera.resetFocus()
                        },
                    )
                }
            )
            focusMark?.let { o ->
                val half = with(LocalDensity.current) { 32.dp.toPx() }
                Box(
                    Modifier
                        .offset { IntOffset((o.x - half).roundToInt(), (o.y - half).roundToInt()) }
                        .size(64.dp)
                        .border(2.dp, Color(0xFFFFD54F), RoundedCornerShape(6.dp))
                )
            }
        }

        // 左上: 状態表示
        Column(
            Modifier.align(Alignment.TopStart).padding(8.dp)
                .background(Color(0x99000000), RoundedCornerShape(8.dp)).padding(8.dp)
        ) {
            if (stream.serversRunning) {
                Text(
                    "● LIVE  OBS:${stream.tsClients}",
                    color = Color(0xFFFF5252), style = MaterialTheme.typography.labelLarge,
                )
            }
            val r = state.readings
            val lensLabel = state.currentLens?.label?.asString() ?: "-"
            val facesLabel = stringResource(R.string.overlay_faces, r.faces)
            Text(
                buildString {
                    append(lensLabel)
                    r.activePhysicalId?.let { append(" [phys $it]") }
                    append("\nISO ${r.iso ?: "-"}  ${r.exposureTimeNs?.let(::formatShutter) ?: "-"}")
                    r.aperture?.let { append("  f/$it") }
                    append("\nAF ${r.afState}  ${r.focusDistance?.let(::formatFocus) ?: "-"}")
                    r.zoomRatio?.let { append("  ${"%.2f".format(it)}x") }
                    if (r.faces > 0) append("  $facesLabel")
                },
                color = Color.White, style = MaterialTheme.typography.labelMedium,
            )
            state.error?.let { Text(it.asString(), color = Color(0xFFFFAB91), style = MaterialTheme.typography.labelMedium) }
        }

        // 下部: レンズ・ズームのクイック切替
        Row(
            Modifier.align(Alignment.BottomCenter).padding(8.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            caps?.zoomPresets?.forEach { z ->
                FilterChip(
                    selected = abs(state.settings.zoomRatio - z) < 0.05f,
                    onClick = { vm.camera.setZoom(z) },
                    label = { Text(if (z % 1f == 0f) "${z.toInt()}x" else "%.1fx".format(z)) },
                    colors = FilterChipDefaults.filterChipColors(containerColor = Color(0x99000000), labelColor = Color.White),
                )
            }
            state.lenses.forEach { l ->
                FilterChip(
                    selected = l.key == lens?.key,
                    onClick = { vm.camera.selectLens(l) },
                    label = { Text(l.label.asString()) },
                    colors = FilterChipDefaults.filterChipColors(containerColor = Color(0x99000000), labelColor = Color.White),
                )
            }
        }
    }
}

/**
 * 画面の回転 (0/90/180/270)。横 → 逆横の 180° 回転は構成変更として通知されないため、
 * DisplayListener で監視する。
 */
@Composable
internal fun rememberDisplayRotation(): Int {
    val view = LocalView.current
    val context = LocalContext.current
    var rotation by remember { mutableIntStateOf(view.display.rotationDegrees()) }
    DisposableEffect(view, context) {
        val dm = context.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayChanged(displayId: Int) {
                rotation = view.display.rotationDegrees()
            }

            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
        }
        dm.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        rotation = view.display.rotationDegrees()
        onDispose { dm.unregisterDisplayListener(listener) }
    }
    return rotation
}

private fun Display?.rotationDegrees(): Int = when (this?.rotation) {
    Surface.ROTATION_90 -> 90
    Surface.ROTATION_180 -> 180
    Surface.ROTATION_270 -> 270
    else -> 0
}
