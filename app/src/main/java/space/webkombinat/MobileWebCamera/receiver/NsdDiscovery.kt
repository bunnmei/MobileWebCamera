package space.webkombinat.MobileWebCamera.receiver

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import space.webkombinat.MobileWebCamera.stream.NSD_SERVICE_TYPE
import javax.inject.Inject

data class Peer(val name: String, val host: String, val port: Int)

/** 同一 LAN 上の送信端末を NSD で探す。 */
class NsdDiscovery @Inject constructor(@ApplicationContext context: Context) {
    private val nsd = context.getSystemService(NsdManager::class.java)

    fun peers(): Flow<List<Peer>> = callbackFlow {
        val found = linkedMapOf<String, Peer>()
        fun publish() { trySend(found.values.toList()) }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) { publish() }
            override fun onServiceFound(s: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsd.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(i: NsdServiceInfo, code: Int) {}
                    override fun onServiceResolved(i: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val host = i.host?.hostAddress ?: return
                        synchronized(found) { found[i.serviceName] = Peer(i.serviceName, host, i.port) }
                        publish()
                    }
                })
            }
            override fun onServiceLost(s: NsdServiceInfo) {
                synchronized(found) { found.remove(s.serviceName) }
                publish()
            }
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, code: Int) { close() }
            override fun onStopDiscoveryFailed(t: String, code: Int) {}
        }
        nsd.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose { runCatching { nsd.stopServiceDiscovery(listener) } }
    }
}
