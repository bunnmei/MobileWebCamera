package space.webkombinat.MobileWebCamera.camera

import space.webkombinat.MobileWebCamera.R.string as S
import space.webkombinat.MobileWebCamera.util.UiText
import space.webkombinat.MobileWebCamera.util.raw
import space.webkombinat.MobileWebCamera.util.text
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Display
import android.view.OrientationEventListener
import android.view.Surface
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import space.webkombinat.MobileWebCamera.service.StreamingService
import space.webkombinat.MobileWebCamera.stream.H264Encoder
import space.webkombinat.MobileWebCamera.stream.StreamManager
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Camera2 の制御。すべての状態は専用の "Camera" スレッド上でのみ変更する。
 * UI からの呼び出しはスレッドセーフ（内部でポストする）。
 */
@Singleton
class CameraController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val manager: CameraManager,
    private val streams: StreamManager,
) {
    private val thread = HandlerThread("Camera").apply { start() }
    private val handler = Handler(thread.looper)
    private val executor = Executor { handler.post(it) }

    private val _state = MutableStateFlow(CameraUiState())
    val state: StateFlow<CameraUiState> = _state.asStateFlow()

    // ---- 以下 Camera スレッド専用 ----
    private var hasPermission = false
    private var lenses: List<LensInfo> = emptyList()
    private var lens: LensInfo? = null
    private var caps: CameraCapabilities? = null
    private var dump: List<Pair<String, String>> = emptyList()
    private var physicalKeys: Set<CaptureRequest.Key<*>> = emptySet()
    private var usePhysicalStream = false

    private var device: CameraDevice? = null
    private var openToken = 0
    private var opening = false
    private var session: CameraCaptureSession? = null
    private var sessionSurfaces: List<Surface> = emptyList()
    private var sessionGen = 0
    private val closeActions = HashMap<CameraCaptureSession, MutableList<() -> Unit>>()

    private var settings = CameraSettings()
    private var streamConfig = StreamConfig()
    private var previewSize: Size? = null
    private var previewSurface: Surface? = null
    private var previewSurfaceSize: Size? = null

    private var encoder: H264Encoder? = null
    private var streaming = false

    /** 端末の物理的な向き (OrientationEventListener 基準, 0/90/180/270)。-1 = 不明 */
    private var deviceOrientation = -1
    private var streamRotation = 0

    // 加速度センサーで端末の向きを検出（前景サービス中はバックグラウンドでも動作）
    private val orientationListener = object : OrientationEventListener(context) {
        override fun onOrientationChanged(deg: Int) {
            if (deg == ORIENTATION_UNKNOWN) return
            val bucket = StreamGeometry.orientationBucket(deg, deviceOrientation) ?: return
            post {
                if (deviceOrientation != bucket) {
                    deviceOrientation = bucket
                    updateStreamRotation()
                }
            }
        }
    }

    private var readings = LiveReadings()
    private var lastReadingsAt = 0L
    private var error: UiText? = null

    // =========================================================== 公開 API

    fun onPermissionGranted() = post {
        if (hasPermission) return@post
        hasPermission = true
        lenses = runCatching { CapabilitiesParser.enumerateLenses(manager) }.getOrElse {
            error = text(S.error_enumerate_cameras, it.describe())
            emptyList()
        }
        lenses.firstOrNull { it.facing == CameraMetadata.LENS_FACING_BACK }?.let { selectLensInternal(it) }
            ?: lenses.firstOrNull()?.let { selectLensInternal(it) }
        publish()
    }

    fun selectLens(target: LensInfo) = post {
        if (target.key == lens?.key) return@post
        selectLensInternal(target)
    }

    /**
     * プレビュー Surface を設定。null を渡した場合はカメラがその Surface を使わなくなるまでブロックする
     * （SurfaceHolder.Callback.surfaceDestroyed から呼ぶため）。
     */
    fun setPreviewSurface(surface: Surface?, size: Size?) {
        if (surface != null) {
            post {
                previewSurface = surface
                previewSurfaceSize = size
                ensureCamera()
            }
            return
        }
        val latch = CountDownLatch(1)
        post {
            previewSurface = null
            previewSurfaceSize = null
            val s = session
            if (s != null && sessionSurfaces.any { it !== encoder?.inputSurface }) {
                runCatching { s.stopRepeating(); s.abortCaptures() }
                closeActions.getOrPut(s) { mutableListOf() } += { latch.countDown() }
                runCatching { s.close() }
                session = null
                sessionSurfaces = emptyList()
            } else {
                latch.countDown()
            }
            ensureCamera()
        }
        latch.await(1500, TimeUnit.MILLISECONDS)
    }

    fun startStreaming() = post {
        if (streaming) return@post
        streams.startServers()
        if (!streams.status.value.serversRunning) {
            error = streams.status.value.error
            publish()
            return@post
        }
        streaming = true
        if (deviceOrientation < 0) deviceOrientation = orientationFromDisplay()
        orientationListener.enable()
        try {
            rebuildEncoder()
        } catch (e: Exception) {
            // エンコーダを作れないまま「配信中」にならないよう巻き戻す
            Log.e(TAG, "encoder start failed", e)
            streaming = false
            orientationListener.disable()
            streams.stopServers()
            error = text(S.error_server_start, e.describe())
            publish()
            return@post
        }
        ensureCamera()
        ContextCompat.startForegroundService(context, Intent(context, StreamingService::class.java))
        publish()
    }

    fun stopStreaming() = post {
        if (!streaming) return@post
        streaming = false
        orientationListener.disable()
        streams.detachEncoder()
        encoder?.let { old -> releaseAfterSessionClosed { old.release() } }
        encoder = null
        streams.stopServers()
        ensureCamera()
        context.stopService(Intent(context, StreamingService::class.java))
        publish()
    }

    fun setStreamSize(size: Size) = post {
        if (size == streamConfig.size) return@post
        streamConfig = adjustStreamConfig(streamConfig.copy(size = size))
        previewSize = choosePreviewSize()
        if (streaming) rebuildEncoder()
        if (device != null) createSession()
        publish()
    }

    fun setFps(range: Range<Int>) = post {
        streamConfig = streamConfig.copy(fps = range)
        if (streaming) {
            rebuildEncoder()
            createSession()
        } else applyRepeating()
        publish()
    }

    fun setBitrate(bps: Int) = post {
        streamConfig = streamConfig.copy(bitrate = bps)
        streams.setBitrate(bps)
        publish()
    }

    fun setEnum(id: String, value: Int) = updateSettings { s ->
        var next = s.copy(enums = s.enums + (id to value))
        when (id) {
            CaptureRequest.CONTROL_AE_MODE.name -> if (value == CameraMetadata.CONTROL_AE_MODE_OFF) {
                // 自動露出の現在値からマニュアルを開始
                next = next.copy(
                    iso = readings.iso ?: next.iso,
                    exposureTimeNs = readings.exposureTimeNs ?: next.exposureTimeNs,
                )
            }

            CaptureRequest.CONTROL_AF_MODE.name -> if (value == CameraMetadata.CONTROL_AF_MODE_OFF) {
                next = next.copy(focusDistance = readings.focusDistance ?: next.focusDistance)
            }
        }
        next
    }

    fun setFloat(id: String, value: Float) = updateSettings { it.copy(floats = it.floats + (id to value)) }
    fun setFocusDistance(d: Float) = updateSettings { it.copy(focusDistance = d) }
    fun setIso(iso: Int) = updateSettings { it.copy(iso = iso) }
    fun setExposureTime(ns: Long) = updateSettings { it.copy(exposureTimeNs = ns) }
    fun setEv(ev: Int) = updateSettings { it.copy(evCompensation = ev) }
    fun setAeLock(lock: Boolean) = updateSettings { it.copy(aeLock = lock) }
    fun setAwbLock(lock: Boolean) = updateSettings { it.copy(awbLock = lock) }
    fun setColorTemperature(k: Int) = updateSettings { it.copy(colorTemperature = k) }
    fun setColorTint(t: Int) = updateSettings { it.copy(colorTint = t) }
    fun setZoom(ratio: Float) = updateSettings { s ->
        val r = caps?.zoomRange?.clamp(ratio) ?: ratio
        s.copy(zoomRatio = r)
    }

    fun setTorch(on: Boolean) = updateSettings { it.copy(torch = on) }
    fun setTorchStrength(level: Int) = updateSettings { it.copy(torchStrength = level) }

    /** プレビュー上の正規化座標をタップ → AF/AE 領域設定 + AF トリガー */
    fun tapToFocus(nx: Float, ny: Float, displayRotationDeg: Int) = post {
        val c = caps ?: return@post
        val l = lens ?: return@post
        val p = MeteringMath.viewToSensor(
            nx, ny, c.sensorOrientation, displayRotationDeg, l.facing == CameraMetadata.LENS_FACING_FRONT
        )
        val afModes = c.optionValues(CaptureRequest.CONTROL_AF_MODE)
        var enums = settings.enums
        if (CameraMetadata.CONTROL_AF_MODE_AUTO in afModes &&
            enums[CaptureRequest.CONTROL_AF_MODE.name] != CameraMetadata.CONTROL_AF_MODE_OFF
        ) {
            enums = enums + (CaptureRequest.CONTROL_AF_MODE.name to CameraMetadata.CONTROL_AF_MODE_AUTO)
        }
        settings = settings.copy(meteringPoint = p, enums = enums)
        applyRepeating()
        triggerAf()
        publish()
    }

    /** タップ測光を解除してコンティニュアス AF に戻す */
    fun resetFocus() = post {
        val afModes = caps?.optionValues(CaptureRequest.CONTROL_AF_MODE).orEmpty()
        val mode = listOf(
            CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
            CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
        ).firstOrNull { it in afModes }
        settings = settings.copy(
            meteringPoint = null,
            enums = if (mode != null) settings.enums + (CaptureRequest.CONTROL_AF_MODE.name to mode) else settings.enums,
        )
        cancelAf()
        applyRepeating()
        publish()
    }

    fun requestKeyFrame() = streams.requestKeyFrame()

    fun setRotationMode(mode: RotationMode) = post {
        streamConfig = streamConfig.copy(rotationMode = mode)
        updateStreamRotation()
    }

    // =========================================================== 内部処理

    private fun post(block: () -> Unit) {
        handler.post {
            try {
                block()
            } catch (e: Exception) {
                Log.e(TAG, "camera op failed", e)
                error = raw(e.describe())
                publish()
            }
        }
    }

    private fun updateSettings(transform: (CameraSettings) -> CameraSettings) = post {
        settings = transform(settings)
        applyRepeating()
        publish()
    }

    private fun selectLensInternal(target: LensInfo) {
        closeCamera()
        lens = target
        error = null
        val logical = manager.getCameraCharacteristics(target.cameraId)
        val capsChars = target.physicalId?.let { manager.getCameraCharacteristics(it) } ?: logical
        val physicalFocals = if (target.isLogicalMulti) {
            logical.physicalCameraIds.mapNotNull { pid ->
                runCatching { CapabilitiesParser.equivalentFocal(manager.getCameraCharacteristics(pid)) }.getOrNull()
            }.filter { it > 0f }
        } else emptyList()
        val parsed = CapabilitiesParser.parse(capsChars, physicalFocals)
        caps = parsed
        dump = CapabilitiesParser.dump(capsChars)
        physicalKeys = if (target.physicalId != null) {
            logical.availablePhysicalCameraRequestKeys.orEmpty().toSet()
        } else emptySet()
        usePhysicalStream = target.physicalId != null
        settings = CameraSettings(zoomRatio = parsed.zoomRange.clamp(1f))
        streamConfig = adjustStreamConfig(streamConfig)
        previewSize = choosePreviewSize()
        readings = LiveReadings()
        if (streaming && (encoder?.inputWidth != streamConfig.size.width || encoder?.inputHeight != streamConfig.size.height)) {
            rebuildEncoder()
        }
        updateStreamRotation() // 前面/背面でセンサーの向きが違うため再計算
        ensureCamera()
    }

    private fun adjustStreamConfig(cfg: StreamConfig): StreamConfig =
        caps?.let { StreamGeometry.fitStreamConfig(cfg, it) } ?: cfg

    private fun choosePreviewSize(): Size = StreamGeometry.previewSizeFor(streamConfig.size, caps)

    private fun rebuildEncoder() {
        val cfg = streamConfig
        streamRotation = targetRotation()
        val (enc, old) = streams.replaceEncoder(
            cfg.size.width, cfg.size.height, streamRotation, cfg.fps.upper, cfg.bitrate,
        )
        encoder = enc
        old?.let { releaseAfterSessionClosed { it.release() } }
        publish()
    }

    /** 固定の持ち方が選ばれていればそれ、自動ならセンサーで検出した持ち方 */
    private fun effectiveHolding(): Int =
        streamConfig.rotationMode.deviceOrientation ?: deviceOrientation

    private fun targetRotation(): Int =
        effectiveHolding().takeIf { it >= 0 }?.let(::rotationFor) ?: streamRotation

    /** 配信映像を正立させる回転量を決めてエンコーダへ反映 */
    private fun updateStreamRotation() {
        val target = targetRotation()
        val enc = encoder
        if (enc != null && enc.swapped != (target % 180 == 90)) {
            // 縦持ち ↔ 横持ち: 映像の縦横が変わるのでエンコーダとセッションを作り直す
            rebuildEncoder()
            if (device != null) createSession()
            return
        }
        streamRotation = target
        enc?.rotation = target
        publish()
    }

    /**
     * センサーの向きと端末の持ち方 [dev] から、映像を正立させるのに必要な時計回りの回転を求める。
     * カメラ情報が未取得なら null（直前の値を維持）。
     */
    private fun rotationFor(dev: Int): Int? {
        val c = caps ?: return null
        val l = lens ?: return null
        return StreamGeometry.rotationFor(c.sensorOrientation, l.facing == CameraMetadata.LENS_FACING_FRONT, dev)
    }

    /** センサー値が来る前の初期値として画面の回転から端末の向きを推定 */
    private fun orientationFromDisplay(): Int {
        val rot = context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: return -1
        return StreamGeometry.orientationFromDisplayRotation(rot)
    }

    private fun releaseAfterSessionClosed(action: () -> Unit) {
        val s = session
        if (s == null) action() else closeActions.getOrPut(s) { mutableListOf() } += action
    }

    private fun runCloseActions(s: CameraCaptureSession) {
        closeActions.remove(s)?.forEach { runCatching(it) }
    }

    private fun ensureCamera() {
        val needed = hasPermission && lens != null && (previewSurface != null || streaming)
        when {
            needed && device == null && !opening -> openCamera()
            !needed && (device != null || opening) -> closeCamera()
            device != null -> createSession()
        }
    }

    @SuppressLint("MissingPermission")
    private fun openCamera() {
        val l = lens ?: return
        opening = true
        val token = ++openToken
        try {
            manager.openCamera(l.cameraId, executor, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) {
                    if (token != openToken) {
                        d.close(); return
                    }
                    opening = false
                    device = d
                    initDefaults(d)
                    publish()
                    createSession()
                }

                override fun onDisconnected(d: CameraDevice) {
                    onDeviceGone(d, token, text(S.error_camera_disconnected))
                }

                override fun onError(d: CameraDevice, code: Int) {
                    onDeviceGone(d, token, text(S.error_camera, code))
                }
            })
        } catch (e: Exception) {
            opening = false
            error = text(S.error_open_camera, e.describe())
            publish()
        }
    }

    private fun onDeviceGone(d: CameraDevice, token: Int, message: UiText) {
        d.close()
        if (token != openToken) return
        opening = false
        if (device === d) {
            device = null
            session = null
            sessionSurfaces = emptyList()
        }
        error = message
        publish()
    }

    private fun closeCamera() {
        openToken++
        opening = false
        session?.let { runCatching { it.close() } }
        session = null
        sessionSurfaces = emptyList()
        device?.close()
        device = null
        publish()
    }

    /** TEMPLATE_RECORD の既定値を各コントロールの初期値として取り込む */
    private fun initDefaults(d: CameraDevice) {
        val c = caps ?: return
        val template = d.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
        val enums = HashMap<String, Int>()
        for (ctl in c.enumControls) {
            val v = template.get(ctl.key)
            enums[ctl.id] = if (v != null && ctl.options.any { it.value == v }) v else ctl.options.first().value
        }
        if (CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO in c.optionValues(CaptureRequest.CONTROL_AF_MODE)) {
            enums[CaptureRequest.CONTROL_AF_MODE.name] = CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO
        }
        val floats = HashMap<String, Float>()
        for (ctl in c.floatControls) {
            floats[ctl.id] = template.get(ctl.key) ?: ctl.options.first()
        }
        settings = settings.copy(
            enums = enums,
            floats = floats,
            iso = c.isoRange?.clamp(100) ?: 100,
            exposureTimeNs = c.exposureTimeRange?.clamp(16_666_666L) ?: 16_666_666L,
            colorTemperature = c.cctRange?.clamp(5500) ?: 5500,
            torchStrength = c.torchStrengthMax.coerceAtLeast(1),
        )
    }

    private fun createSession() {
        val d = device ?: return
        val surfaces = buildList {
            val p = previewSurface
            if (p != null && p.isValid && previewSurfaceSize == previewSize) add(p)
            encoder?.inputSurface?.let { add(it) }
        }
        val gen = ++sessionGen
        val old = session
        session = null
        sessionSurfaces = emptyList()
        if (surfaces.isEmpty()) {
            old?.let { runCatching { it.close() } }
            return
        }
        val physicalId = streamingPhysicalId()
        val outputs = surfaces.map { s ->
            OutputConfiguration(s).also { oc -> physicalId?.let { oc.setPhysicalCameraId(it) } }
        }
        val config = SessionConfiguration(
            SessionConfiguration.SESSION_REGULAR, outputs, executor,
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    if (gen != sessionGen || device !== d) {
                        s.close(); return
                    }
                    session = s
                    sessionSurfaces = surfaces
                    error = null
                    applyRepeating()
                    publish()
                }

                override fun onConfigureFailed(s: CameraCaptureSession) {
                    if (gen == sessionGen) {
                        if (physicalId != null) {
                            // 物理カメラ単体出力に失敗したら論理カメラとして再試行
                            usePhysicalStream = false
                            error = text(S.error_physical_fallback, physicalId)
                            createSession()
                        } else {
                            error = text(S.error_session, streamConfig.size.toString())
                        }
                        publish()
                    }
                    runCloseActions(s)
                }

                override fun onClosed(s: CameraCaptureSession) {
                    runCloseActions(s)
                }
            },
        )
        if (physicalId != null && Build.VERSION.SDK_INT >= 29) {
            val supported = runCatching { d.isSessionConfigurationSupported(config) }.getOrDefault(true)
            if (!supported) {
                usePhysicalStream = false
                error = text(S.error_physical_fallback, physicalId)
                createSession()
                return
            }
        }
        d.createCaptureSession(config)
    }

    /** 物理カメラ単体で流しているときの物理カメラ ID */
    private fun streamingPhysicalId(): String? = lens?.physicalId?.takeIf { usePhysicalStream }

    private fun buildRequest(trigger: Int? = null): CaptureRequest? {
        val d = device ?: return null
        if (sessionSurfaces.isEmpty()) return null
        val pid = streamingPhysicalId()
        val b = if (pid != null) d.createCaptureRequest(CameraDevice.TEMPLATE_RECORD, setOf(pid))
        else d.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
        sessionSurfaces.forEach(b::addTarget)
        val w = RequestWriter(b, pid, physicalKeys)
        caps?.let { w.applySettings(it, settings, streamConfig.fps) }
        if (trigger != null) w.put(CaptureRequest.CONTROL_AF_TRIGGER, trigger)
        return b.build()
    }

    private fun applyRepeating() {
        val s = session ?: return
        val req = buildRequest() ?: return
        try {
            s.setRepeatingRequest(req, captureCallback, handler)
        } catch (e: Exception) {
            Log.w(TAG, "setRepeatingRequest failed", e)
            error = text(S.error_apply_settings, e.describe())
        }
    }

    private fun triggerAf() {
        val s = session ?: return
        cancelAf()
        buildRequest(CameraMetadata.CONTROL_AF_TRIGGER_START)?.let { runCatching { s.capture(it, captureCallback, handler) } }
    }

    private fun cancelAf() {
        val s = session ?: return
        buildRequest(CameraMetadata.CONTROL_AF_TRIGGER_CANCEL)?.let { runCatching { s.capture(it, captureCallback, handler) } }
    }

    private val captureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(s: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastReadingsAt < 200) return
            lastReadingsAt = now
            readings = result.toReadings()
            publish()
        }
    }

    private fun publish() {
        _state.value = CameraUiState(
            hasPermission = hasPermission,
            lenses = lenses,
            currentLens = lens,
            caps = caps,
            settings = settings,
            streamConfig = streamConfig,
            previewSize = previewSize,
            readings = readings,
            cameraOpen = device != null,
            streaming = streaming,
            streamRotation = streamRotation,
            effectiveHolding = effectiveHolding(),
            error = error,
            characteristics = dump,
        )
    }

    private companion object {
        const val TAG = "CameraController"

        fun Throwable.describe(): String = message ?: toString()
    }
}
