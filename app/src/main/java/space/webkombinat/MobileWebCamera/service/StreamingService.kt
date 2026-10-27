package space.webkombinat.MobileWebCamera.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import space.webkombinat.MobileWebCamera.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import space.webkombinat.MobileWebCamera.R
import space.webkombinat.MobileWebCamera.stream.ScreenCaptureController
import javax.inject.Inject

/**
 * 配信中にアプリがバックグラウンドへ回ってもカメラ・ネットワークを維持するための前景サービス。
 * 実際の処理は CameraController / StreamManager (Singleton) が行う。
 */
@AndroidEntryPoint
class StreamingService : Service() {

    @Inject lateinit var screen: ScreenCaptureController

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification: Notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .build()

        val captureScreen = intent?.getBooleanExtra(EXTRA_SCREEN, false) == true
        if (Build.VERSION.SDK_INT >= 30) {
            val type = if (captureScreen) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            else ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        if (captureScreen) {
            // MediaProjection は前景サービス開始後でないと取得できない (Android 14+)
            @Suppress("DEPRECATION")
            val data = intent?.getParcelableExtra<Intent>(EXTRA_DATA)
            if (data == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            screen.start(
                intent.getIntExtra(EXTRA_RESULT_CODE, 0), data,
                intent.getIntExtra(EXTRA_FPS, 30), intent.getIntExtra(EXTRA_BITRATE, 8_000_000),
            )
        }

        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MobileWebCamera:stream")
                .apply { acquire() }
        }
        if (wifiLock == null) {
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            else WifiManager.WIFI_MODE_FULL_HIGH_PERF
            wifiLock = applicationContext.getSystemService(WifiManager::class.java)
                .createWifiLock(mode, "MobileWebCamera:stream")
                .apply { acquire() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wifiLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        wifiLock = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_SCREEN = "screen"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_DATA = "data"
        private const val EXTRA_FPS = "fps"
        private const val EXTRA_BITRATE = "bitrate"

        /** 画面配信用の起動 Intent（MediaProjection の許可結果を渡す） */
        fun screenIntent(context: Context, resultCode: Int, data: Intent, fps: Int, bitrate: Int) =
            Intent(context, StreamingService::class.java)
                .putExtra(EXTRA_SCREEN, true)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
                .putExtra(EXTRA_FPS, fps)
                .putExtra(EXTRA_BITRATE, bitrate)

        private const val CHANNEL_ID = "streaming"
        private const val NOTIFICATION_ID = 1
    }
}
