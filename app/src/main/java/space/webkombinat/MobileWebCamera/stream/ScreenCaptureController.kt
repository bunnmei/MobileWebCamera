package space.webkombinat.MobileWebCamera.stream

import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import space.webkombinat.MobileWebCamera.service.StreamingService
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 画面配信。MediaProjection の VirtualDisplay をカメラと同じエンコーダ ([StreamManager]) の入力 Surface に流す。
 * 前景サービス ([StreamingService]) が mediaProjection タイプで起動した後に [start] を呼ぶこと。
 */
@Singleton
class ScreenCaptureController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val streams: StreamManager,
) {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private val main = Handler(Looper.getMainLooper())

    @Synchronized
    fun start(resultCode: Int, data: Intent, fps: Int, bitrate: Int) {
        if (_active.value) return
        streams.startServers()
        if (!streams.status.value.serversRunning) {
            finish()
            return
        }
        try {
            val p = context.getSystemService(MediaProjectionManager::class.java)
                .getMediaProjection(resultCode, data) ?: throw IllegalStateException("MediaProjection unavailable")
            projection = p
            // Android 14+: VirtualDisplay を作る前にコールバックの登録が必要
            p.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() = stop()
            }, main)

            val metrics = context.resources.displayMetrics
            val (w, h) = captureSize(metrics.widthPixels, metrics.heightPixels)
            val (enc, old) = streams.replaceEncoder(w, h, 0, fps, bitrate)
            old?.release()
            display = p.createVirtualDisplay(
                "MobileWebCameraScreen", w, h, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, enc.inputSurface, null, null,
            )
            _active.value = true
        } catch (e: Exception) {
            Log.e(TAG, "screen capture start failed", e)
            stop()
        }
    }

    @Synchronized
    fun stop() {
        display?.release()
        display = null
        projection?.stop()
        projection = null
        finish()
    }

    private fun finish() {
        streams.detachEncoder()?.release()
        streams.stopServers()
        _active.value = false
        context.stopService(Intent(context, StreamingService::class.java))
    }

    /** 長辺 1920 以内、16 の倍数で、エンコーダが対応するサイズにする */
    private fun captureSize(width: Int, height: Int): Pair<Int, Int> {
        var scale = minOf(1f, MAX_LONG_SIDE / maxOf(width, height))
        while (true) {
            val w = ((width * scale).toInt() / 16 * 16).coerceAtLeast(16)
            val h = ((height * scale).toInt() / 16 * 16).coerceAtLeast(16)
            if (EncoderSupport.isSizeSupported(w, h) || scale < 0.2f) return w to h
            scale *= 0.75f
        }
    }

    private companion object {
        const val TAG = "ScreenCapture"
        const val MAX_LONG_SIDE = 1920f
    }
}
