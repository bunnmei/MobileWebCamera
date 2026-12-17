package space.webkombinat.MobileWebCamera.stream

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

const val NSD_SERVICE_TYPE = "_mobilewebcam._tcp."

/** 受信側アプリが同一 LAN 上で送信端末を見つけられるよう mDNS (NSD) で告知する。 */
@Singleton
class NsdAdvertiser @Inject constructor(@ApplicationContext context: Context) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private var listener: NsdManager.RegistrationListener? = null

    @Synchronized
    fun register(port: Int) {
        if (listener != null) return
        val info = NsdServiceInfo().apply {
            serviceName = "MobileWebCamera-${android.os.Build.MODEL}"
            serviceType = NSD_SERVICE_TYPE
            setPort(port)
        }
        val l = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, code: Int) {
                Log.w(TAG, "NSD register failed: $code")
                listener = null
            }
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, code: Int) {}
        }
        listener = l
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, l) }
            .onFailure { listener = null; Log.w(TAG, "NSD register failed", it) }
    }

    @Synchronized
    fun unregister() {
        listener?.let { l -> runCatching { nsd.unregisterService(l) } }
        listener = null
    }

    private companion object {
        const val TAG = "NsdAdvertiser"
    }
}
