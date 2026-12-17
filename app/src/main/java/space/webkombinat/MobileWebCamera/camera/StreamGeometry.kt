package space.webkombinat.MobileWebCamera.camera

import android.util.Range
import android.util.Size
import android.view.Surface
import kotlin.math.abs

/** 配信サイズ・プレビューサイズ・映像の回転を決める純粋な計算（Camera2 の状態に依存しない）。 */
internal object StreamGeometry {

    /** プレビューの上限幅。これより大きいと端末によってはセッション構成に失敗する */
    private const val MAX_PREVIEW_WIDTH = 1920

    /** 向きを切り替えるまでに必要な傾き（ヒステリシス） */
    private const val ORIENTATION_HYSTERESIS_DEG = 60

    /** [cfg] のサイズと fps を [caps] が対応する値に寄せる（対応していればそのまま） */
    fun fitStreamConfig(cfg: StreamConfig, caps: CameraCapabilities): StreamConfig {
        val sizes = caps.streamSizes
        val size = when {
            sizes.isEmpty() || cfg.size in sizes -> cfg.size
            else -> {
                val aspect = cfg.size.width.toFloat() / cfg.size.height
                val area = cfg.size.width * cfg.size.height
                sizes.minBy {
                    abs(it.width.toFloat() / it.height - aspect) * 10f +
                        abs(it.width * it.height - area).toFloat() / area
                }
            }
        }
        val fps = closestFps(cfg.fps, caps.fpsRanges)
        return cfg.copy(size = size, fps = fps)
    }

    private fun closestFps(fps: Range<Int>, ranges: List<Range<Int>>): Range<Int> = when {
        ranges.isEmpty() || fps in ranges -> fps
        else -> ranges.firstOrNull { it.lower == 30 && it.upper == 30 }
            ?: ranges.minBy { abs(it.upper - 30) * 10 + (it.upper - it.lower) }
    }

    /** 配信サイズ [target] と同じ縦横比で、上限幅以内の最大のプレビューサイズ */
    fun previewSizeFor(target: Size, caps: CameraCapabilities?): Size {
        val sizes = caps?.previewSizes.orEmpty()
        if (sizes.isEmpty() || target in sizes) return target
        val aspect = target.width.toFloat() / target.height
        val capped = sizes.filter { it.width <= MAX_PREVIEW_WIDTH }
        return capped.filter { abs(it.width.toFloat() / it.height - aspect) < 0.02f }.maxByOrNull { it.width * it.height }
            ?: capped.maxByOrNull { it.width * it.height }
            ?: target
    }

    /**
     * センサーの向きと端末の持ち方 [deviceOrientation] から、映像を正立させるのに必要な時計回りの回転を求める。
     */
    fun rotationFor(sensorOrientation: Int, frontFacing: Boolean, deviceOrientation: Int): Int =
        if (frontFacing) (sensorOrientation - deviceOrientation + 360) % 360
        else (sensorOrientation + deviceOrientation) % 360

    /**
     * 加速度センサーの角度 [deg] を 0/90/180/270 に丸める。
     * 現在の向き [current]（-1 = 不明）から十分に傾いていなければ null（切り替えない）。
     */
    fun orientationBucket(deg: Int, current: Int): Int? {
        if (current >= 0) {
            val d = abs(deg - current) % 360
            if (minOf(d, 360 - d) < ORIENTATION_HYSTERESIS_DEG) return null
        }
        return ((deg + 45) / 90 * 90) % 360
    }

    /** 画面の回転 (Surface.ROTATION_*) を OrientationEventListener 基準の端末の向きに変換する */
    fun orientationFromDisplayRotation(rotation: Int): Int {
        val deg = when (rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        return (360 - deg) % 360
    }
}
