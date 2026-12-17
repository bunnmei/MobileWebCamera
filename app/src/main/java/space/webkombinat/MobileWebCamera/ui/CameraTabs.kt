package space.webkombinat.MobileWebCamera.ui

import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.os.Build
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import space.webkombinat.MobileWebCamera.R
import space.webkombinat.MobileWebCamera.camera.CameraCapabilities
import space.webkombinat.MobileWebCamera.camera.CameraController
import space.webkombinat.MobileWebCamera.camera.CameraUiState
import space.webkombinat.MobileWebCamera.camera.ControlGroup
import space.webkombinat.MobileWebCamera.camera.FloatChoiceControl
import space.webkombinat.MobileWebCamera.ui.components.ChoiceChips
import space.webkombinat.MobileWebCamera.ui.components.Hint
import space.webkombinat.MobileWebCamera.ui.components.LabeledSlider
import space.webkombinat.MobileWebCamera.ui.components.LogSlider
import space.webkombinat.MobileWebCamera.ui.components.SectionTitle
import space.webkombinat.MobileWebCamera.ui.components.SwitchRow
import space.webkombinat.MobileWebCamera.ui.components.formatFocus
import space.webkombinat.MobileWebCamera.ui.components.formatShutter
import space.webkombinat.MobileWebCamera.util.asString
import kotlin.math.roundToInt

/** 動画なので露出時間の上限はフレーム間隔程度に抑える（最大 1/2 秒） */
private const val MAX_EXPOSURE_NS = 500_000_000L

/** [group] に属する enum コントロールをチップで並べる */
@Composable
internal fun EnumGroup(state: CameraUiState, caps: CameraCapabilities, cam: CameraController, group: ControlGroup) {
    val context = LocalContext.current
    caps.enumControls.filter { it.group == group }.forEach { ctl ->
        ChoiceChips(
            title = ctl.label.asString(),
            options = ctl.options,
            selected = ctl.options.firstOrNull { it.value == state.settings.enums[ctl.id] },
            label = { it.label.resolve(context) },
            onSelect = { cam.setEnum(ctl.id, it.value) },
        )
    }
}

@Composable
private fun FloatChoice(state: CameraUiState, cam: CameraController, ctl: FloatChoiceControl) {
    ChoiceChips(ctl.label.asString(), ctl.options, state.settings.floats[ctl.id], { "%.2f".format(it) }) {
        cam.setFloat(ctl.id, it)
    }
}

// ------------------------------------------------------------------ レンズ

@Composable
internal fun LensTab(state: CameraUiState, caps: CameraCapabilities, cam: CameraController) {
    val context = LocalContext.current
    ChoiceChips(
        title = stringResource(R.string.lens_title),
        options = state.lenses,
        selected = state.lenses.firstOrNull { it.key == state.currentLens?.key },
        label = { it.label.resolve(context) },
        onSelect = cam::selectLens,
    )
    Hint(stringResource(R.string.lens_hint))

    val z = caps.zoomRange
    if (z.upper > z.lower) {
        LogSlider(
            stringResource(R.string.zoom), "%.2fx".format(state.settings.zoomRatio),
            state.settings.zoomRatio.toDouble(), z.lower.toDouble(), z.upper.toDouble(),
        ) { cam.setZoom(it.toFloat()) }
        ChoiceChips(stringResource(R.string.zoom_presets), caps.zoomPresets, null, { "%.1fx".format(it) }, cam::setZoom)
    }

    caps.floatControls.firstOrNull { it.key == CaptureRequest.LENS_FOCAL_LENGTH }?.let { FloatChoice(state, cam, it) }

    if (caps.flashAvailable) {
        SectionTitle(stringResource(R.string.section_light))
        SwitchRow(stringResource(R.string.torch), state.settings.torch, cam::setTorch)
        if (caps.torchStrengthMax > 1) {
            LabeledSlider(
                stringResource(R.string.torch_strength), "${state.settings.torchStrength}/${caps.torchStrengthMax}",
                state.settings.torchStrength.toFloat(), 1f..caps.torchStrengthMax.toFloat(),
                onChange = { cam.setTorchStrength(it.roundToInt()) },
            )
        }
    }
    SectionTitle(stringResource(R.string.section_hardware))
    Hint(stringResource(R.string.hardware_level, caps.hardwareLevel))
    Hint(caps.capabilities.joinToString(", "))
}

// ------------------------------------------------------------------ フォーカス

@Composable
internal fun FocusTab(state: CameraUiState, caps: CameraCapabilities, cam: CameraController) {
    EnumGroup(state, caps, cam, ControlGroup.FOCUS)
    val afMode = state.settings.enums[CaptureRequest.CONTROL_AF_MODE.name]
    val minFocus = caps.minFocusDistance
    if (minFocus == null) {
        Hint(stringResource(R.string.fixed_focus))
        return
    }
    if (afMode == CameraMetadata.CONTROL_AF_MODE_OFF) {
        LabeledSlider(
            stringResource(R.string.focus_position), formatFocus(state.settings.focusDistance),
            state.settings.focusDistance, 0f..minFocus,
            onChange = cam::setFocusDistance,
        )
        Hint(stringResource(R.string.min_focus_distance, formatFocus(minFocus)))
        caps.hyperfocalDistance?.takeIf { it > 0f }?.let { h ->
            OutlinedButton(onClick = { cam.setFocusDistance(h) }) { Text(stringResource(R.string.hyperfocal_distance, formatFocus(h))) }
        }
        OutlinedButton(onClick = { cam.setFocusDistance(0f) }) { Text(stringResource(R.string.focus_infinity)) }
    } else {
        Hint(stringResource(R.string.tap_focus_hint))
        OutlinedButton(onClick = cam::resetFocus) { Text(stringResource(R.string.reset_tap_focus)) }
    }
    SectionTitle(stringResource(R.string.section_current_values))
    Hint(stringResource(R.string.af_readings, state.readings.afState, state.readings.focusDistance?.let(::formatFocus) ?: "-"))
}

// ------------------------------------------------------------------ 露出

@Composable
internal fun ExposureTab(state: CameraUiState, caps: CameraCapabilities, cam: CameraController) {
    EnumGroup(state, caps, cam, ControlGroup.EXPOSURE)
    val s = state.settings
    val aeOff = s.enums[CaptureRequest.CONTROL_AE_MODE.name] == CameraMetadata.CONTROL_AE_MODE_OFF
    // AE 優先モード: 1 = ISO 優先、2 = シャッター優先
    val priority = if (Build.VERSION.SDK_INT >= 36) s.enums[CaptureRequest.CONTROL_AE_PRIORITY_MODE.name] ?: 0 else 0

    val iso = caps.isoRange
    if (iso != null && (aeOff || priority == 1)) {
        LogSlider("ISO", "${s.iso}", s.iso.toDouble(), iso.lower.toDouble(), iso.upper.toDouble()) {
            cam.setIso(it.roundToInt())
        }
    }
    val exp = caps.exposureTimeRange
    if (exp != null && (aeOff || priority == 2)) {
        val maxExp = minOf(exp.upper, MAX_EXPOSURE_NS)
        LogSlider(stringResource(R.string.shutter_speed), formatShutter(s.exposureTimeNs), s.exposureTimeNs.toDouble(),
            exp.lower.toDouble(), maxExp.toDouble()) { cam.setExposureTime(it.toLong()) }
        Hint(stringResource(R.string.long_exposure_hint))
    }
    if (aeOff && iso == null) Hint(stringResource(R.string.no_manual_exposure))

    if (!aeOff) {
        val ev = caps.evRange
        if (ev.upper > ev.lower) {
            LabeledSlider(
                stringResource(R.string.exposure_compensation), "%+.1f EV".format(s.evCompensation * caps.evStep),
                s.evCompensation.toFloat(), ev.lower.toFloat()..ev.upper.toFloat(),
                onChange = { cam.setEv(it.roundToInt()) },
                steps = (ev.upper - ev.lower - 1).coerceAtLeast(0),
            )
        }
        if (caps.aeLockAvailable) SwitchRow(stringResource(R.string.ae_lock), s.aeLock, cam::setAeLock)
    }
    SectionTitle(stringResource(R.string.section_current_values))
    val r = state.readings
    Hint(
        stringResource(
            R.string.exposure_readings,
            r.iso?.toString() ?: "-",
            r.exposureTimeNs?.let(::formatShutter) ?: "-",
            r.frameDurationNs?.let { "%.1ffps".format(1e9 / it) } ?: "-",
        )
    )
}

// ------------------------------------------------------------------ 色

@Composable
internal fun ColorTab(state: CameraUiState, caps: CameraCapabilities, cam: CameraController) {
    EnumGroup(state, caps, cam, ControlGroup.COLOR)
    val s = state.settings
    val awbOff = s.enums[CaptureRequest.CONTROL_AWB_MODE.name] == CameraMetadata.CONTROL_AWB_MODE_OFF
    if (!awbOff) {
        if (caps.awbLockAvailable) SwitchRow(stringResource(R.string.awb_lock), s.awbLock, cam::setAwbLock)
        return
    }
    val range = caps.cctRange
    when {
        range != null -> {
            LabeledSlider(stringResource(R.string.color_temperature), "${s.colorTemperature}K", s.colorTemperature.toFloat(),
                range.lower.toFloat()..range.upper.toFloat(), onChange = { cam.setColorTemperature(it.roundToInt()) })
            LabeledSlider(stringResource(R.string.color_tint), "${s.colorTint}", s.colorTint.toFloat(), -50f..50f,
                onChange = { cam.setColorTint(it.roundToInt()) })
        }

        caps.manualWbGains -> {
            LabeledSlider(stringResource(R.string.color_temperature_approx), "${s.colorTemperature}K", s.colorTemperature.toFloat(),
                2000f..10000f, onChange = { cam.setColorTemperature(it.roundToInt()) })
        }

        else -> Hint(stringResource(R.string.no_manual_wb))
    }
}

// ------------------------------------------------------------------ 詳細

@Composable
internal fun AdvancedTab(state: CameraUiState, caps: CameraCapabilities, cam: CameraController) {
    EnumGroup(state, caps, cam, ControlGroup.ADVANCED)
    caps.floatControls.filter { it.key != CaptureRequest.LENS_FOCAL_LENGTH }.forEach { FloatChoice(state, cam, it) }
    if (caps.enumControls.none { it.group == ControlGroup.ADVANCED } && caps.floatControls.isEmpty()) {
        Hint(stringResource(R.string.no_advanced_settings))
    }
}
