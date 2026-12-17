package space.webkombinat.MobileWebCamera.camera

import android.graphics.Rect
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.ColorSpaceTransform
import android.os.Build
import android.util.Range

/**
 * CaptureRequest.Builder への書き込み。物理カメラ単体で流しているときは、
 * 物理カメラ側でも受け付けるキーを物理カメラにも設定する。
 */
internal class RequestWriter(
    private val builder: CaptureRequest.Builder,
    private val physicalId: String?,
    private val physicalKeys: Set<CaptureRequest.Key<*>>,
) {
    fun <T> put(key: CaptureRequest.Key<T>, value: T) {
        builder.set(key, value)
        val pid = physicalId ?: return
        if (key in physicalKeys) runCatching { builder.setPhysicalCameraKey(key, value, pid) }
    }
}

private val IDENTITY_TRANSFORM =
    ColorSpaceTransform(intArrayOf(1, 1, 0, 1, 0, 1, 0, 1, 1, 1, 0, 1, 0, 1, 0, 1, 1, 1))

/** [s] の設定値を、端末の対応範囲 [c] に収めてリクエストへ書き込む */
internal fun RequestWriter.applySettings(c: CameraCapabilities, s: CameraSettings, fps: Range<Int>) {
    for (ctl in c.enumControls) s.enums[ctl.id]?.let { put(ctl.key, it) }
    for (ctl in c.floatControls) s.floats[ctl.id]?.let { put(ctl.key, it) }
    applyFocus(c, s)
    applyExposure(c, s, fps)
    applyWhiteBalance(c, s)
    val crop = applyZoom(c, s)
    applyTorch(c, s)
    applyMeteringRegion(c, s, crop)
}

private fun RequestWriter.applyFocus(c: CameraCapabilities, s: CameraSettings) {
    val afMode = s.enums[CaptureRequest.CONTROL_AF_MODE.name]
    if (afMode == CameraMetadata.CONTROL_AF_MODE_OFF && c.minFocusDistance != null) {
        put(CaptureRequest.LENS_FOCUS_DISTANCE, s.focusDistance.coerceIn(0f, c.minFocusDistance))
    }
}

private fun RequestWriter.applyExposure(c: CameraCapabilities, s: CameraSettings, fps: Range<Int>) {
    val aeMode = s.enums[CaptureRequest.CONTROL_AE_MODE.name]
    if (aeMode == CameraMetadata.CONTROL_AE_MODE_OFF) {
        c.isoRange?.let { put(CaptureRequest.SENSOR_SENSITIVITY, it.clamp(s.iso)) }
        c.exposureTimeRange?.let { r ->
            val exp = r.clamp(s.exposureTimeNs)
            put(CaptureRequest.SENSOR_EXPOSURE_TIME, exp)
            var frame = maxOf(exp, 1_000_000_000L / fps.upper.coerceAtLeast(1))
            c.maxFrameDuration?.let { frame = frame.coerceAtMost(it) }
            put(CaptureRequest.SENSOR_FRAME_DURATION, frame)
        }
        return
    }
    put(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fps)
    put(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, c.evRange.clamp(s.evCompensation))
    if (c.aeLockAvailable) put(CaptureRequest.CONTROL_AE_LOCK, s.aeLock)
    if (Build.VERSION.SDK_INT >= 36) {
        when (s.enums[CaptureRequest.CONTROL_AE_PRIORITY_MODE.name]) {
            1 -> c.isoRange?.let { put(CaptureRequest.SENSOR_SENSITIVITY, it.clamp(s.iso)) }
            2 -> c.exposureTimeRange?.let { put(CaptureRequest.SENSOR_EXPOSURE_TIME, it.clamp(s.exposureTimeNs)) }
        }
    }
}

private fun RequestWriter.applyWhiteBalance(c: CameraCapabilities, s: CameraSettings) {
    val awbMode = s.enums[CaptureRequest.CONTROL_AWB_MODE.name]
    if (awbMode != CameraMetadata.CONTROL_AWB_MODE_OFF) {
        if (c.awbLockAvailable) put(CaptureRequest.CONTROL_AWB_LOCK, s.awbLock)
        return
    }
    if (Build.VERSION.SDK_INT >= 36 && c.cctRange != null) {
        put(CaptureRequest.COLOR_CORRECTION_MODE, CameraMetadata.COLOR_CORRECTION_MODE_CCT)
        put(CaptureRequest.COLOR_CORRECTION_COLOR_TEMPERATURE, c.cctRange.clamp(s.colorTemperature))
        put(CaptureRequest.COLOR_CORRECTION_COLOR_TINT, s.colorTint)
    } else if (c.manualWbGains) {
        put(CaptureRequest.COLOR_CORRECTION_MODE, CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
        put(CaptureRequest.COLOR_CORRECTION_GAINS, MeteringMath.kelvinToGains(s.colorTemperature))
        put(CaptureRequest.COLOR_CORRECTION_TRANSFORM, IDENTITY_TRANSFORM)
    }
}

/** ズームを設定する。SCALER_CROP_REGION で切り出した場合はその範囲を返す（測光領域の計算に使う） */
private fun RequestWriter.applyZoom(c: CameraCapabilities, s: CameraSettings): Rect? {
    if (c.zoomRatioSupported && Build.VERSION.SDK_INT >= 30) {
        put(CaptureRequest.CONTROL_ZOOM_RATIO, c.zoomRange.clamp(s.zoomRatio))
        return null
    }
    if (c.activeArrayWidth > 0 && s.zoomRatio > 1f) {
        val crop = MeteringMath.cropForZoom(c.activeArrayWidth, c.activeArrayHeight, s.zoomRatio)
        put(CaptureRequest.SCALER_CROP_REGION, crop)
        return crop
    }
    return null
}

private fun RequestWriter.applyTorch(c: CameraCapabilities, s: CameraSettings) {
    if (!c.flashAvailable) return
    if (!s.torch) {
        put(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF)
        return
    }
    put(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_TORCH)
    if (Build.VERSION.SDK_INT >= 35 && c.torchStrengthMax > 1) {
        put(CaptureRequest.FLASH_STRENGTH_LEVEL, s.torchStrength.coerceIn(1, c.torchStrengthMax))
    }
}

private fun RequestWriter.applyMeteringRegion(c: CameraCapabilities, s: CameraSettings, crop: Rect?) {
    val p = s.meteringPoint ?: return
    if (c.activeArrayWidth <= 0) return
    val rect = MeteringMath.meteringRect(p, c.activeArrayWidth, c.activeArrayHeight, crop)
    if (c.maxAfRegions > 0) put(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(rect))
    if (c.maxAeRegions > 0) put(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(rect))
}

/** キャプチャ結果から画面に出す現在値を取り出す */
internal fun TotalCaptureResult.toReadings() = LiveReadings(
    iso = get(CaptureResult.SENSOR_SENSITIVITY),
    exposureTimeNs = get(CaptureResult.SENSOR_EXPOSURE_TIME),
    frameDurationNs = get(CaptureResult.SENSOR_FRAME_DURATION),
    focusDistance = get(CaptureResult.LENS_FOCUS_DISTANCE),
    afState = CameraNames.afState(get(CaptureResult.CONTROL_AF_STATE)),
    focalLength = get(CaptureResult.LENS_FOCAL_LENGTH),
    aperture = get(CaptureResult.LENS_APERTURE),
    zoomRatio = if (Build.VERSION.SDK_INT >= 30) get(CaptureResult.CONTROL_ZOOM_RATIO) else null,
    activePhysicalId = if (Build.VERSION.SDK_INT >= 29) get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID) else null,
    faces = get(CaptureResult.STATISTICS_FACES)?.size ?: 0,
)
