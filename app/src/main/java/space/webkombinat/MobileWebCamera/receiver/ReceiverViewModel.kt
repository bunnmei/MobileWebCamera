package space.webkombinat.MobileWebCamera.receiver

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import space.webkombinat.MobileWebCamera.stream.StreamManager
import space.webkombinat.MobileWebCamera.util.AccessTokenRepository
import space.webkombinat.MobileWebCamera.util.AppMode
import java.net.URLEncoder
import space.webkombinat.MobileWebCamera.util.AppModeRepository
import space.webkombinat.MobileWebCamera.util.ThemeMode
import space.webkombinat.MobileWebCamera.util.ThemeModeRepository
import javax.inject.Inject

@HiltViewModel
class ReceiverViewModel @Inject constructor(
    discovery: NsdDiscovery,
    private val appMode: AppModeRepository,
    private val themes: ThemeModeRepository,
    private val access: AccessTokenRepository,
) : ViewModel() {
    val mode: StateFlow<AppMode> = appMode.mode

    fun setMode(mode: AppMode) = appMode.set(mode)

    val theme: StateFlow<ThemeMode> = themes.mode

    fun setTheme(mode: ThemeMode) = themes.set(mode)

    val peers: StateFlow<List<Peer>> = discovery.peers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var key: String
        get() = access.receiveKey
        set(value) {
            access.receiveKey = value
        }

    /** 接続キーがあれば `?key=` で渡す（送信側の接続制限用） */
    fun urlFor(host: String, port: Int = StreamManager.TS_PORT): String {
        val k = key.trim()
        return if (k.isEmpty()) "http://$host:$port/" else "http://$host:$port/?key=${URLEncoder.encode(k, "UTF-8")}"
    }
}
