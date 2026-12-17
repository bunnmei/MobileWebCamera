package space.webkombinat.MobileWebCamera.receiver

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import space.webkombinat.MobileWebCamera.R
import space.webkombinat.MobileWebCamera.util.UiText
import space.webkombinat.MobileWebCamera.util.asString
import space.webkombinat.MobileWebCamera.util.text

@Composable
fun ReceiverScreen(vm: ReceiverViewModel = hiltViewModel()) {
    val peers by vm.peers.collectAsStateWithLifecycle()
    var url by remember { mutableStateOf<String?>(null) }
    var manualIp by remember { mutableStateOf("") }
    var key by remember { mutableStateOf(vm.key) }

    val target = url
    if (target != null) {
        Player(target, onClose = { url = null })
        return
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.receiver_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.receiver_searching), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            key, { key = it; vm.key = it },
            label = { Text(stringResource(R.string.receiver_key)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        peers.forEach { p ->
            Text(
                "${p.name}  (${p.host}:${p.port})",
                Modifier.fillMaxWidth().clickable { url = vm.urlFor(p.host, p.port) }.padding(vertical = 12.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                manualIp, { manualIp = it.trim() },
                label = { Text(stringResource(R.string.receiver_manual_ip)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { url = vm.urlFor(manualIp) }, enabled = manualIp.isNotEmpty()) {
                Text(stringResource(R.string.receiver_connect))
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Player(url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<UiText?>(null) }
    val player = remember(url) {
        val load = DefaultLoadControl.Builder()
            // 低遅延優先: 再生開始 100ms / 再バッファ後 250ms
            .setBufferDurationsMs(250, 1_000, 100, 250)
            .build()
        ExoPlayer.Builder(context).setLoadControl(load).build().apply {
            val handler = android.os.Handler(applicationLooper)
            setMediaItem(MediaItem.Builder().setUri(url).setMimeType(MimeTypes.VIDEO_MP2T).build())
            addListener(object : Player.Listener {
                override fun onPlayerError(e: PlaybackException) {
                    val forbidden = generateSequence(e.cause) { it.cause }
                        .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                        .any { it.responseCode == 403 }
                    if (forbidden) {
                        // 接続キーが違う/必要: 再試行しても同じなので止める
                        error = text(R.string.receiver_key_rejected)
                        return
                    }
                    error = text(R.string.receiver_error, e.message ?: e.errorCodeName)
                    // 送信側が止まった/切れたときは少し待って再接続
                    handler.postDelayed({ prepare() }, 2_000)
                }
            })
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ PlayerView(it).apply { this.player = player; useController = false } }, Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.TopStart).padding(8.dp)) {
            TextButton(
                onClick = onClose,
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
            ) {
                Text(stringResource(R.string.receiver_disconnect))
            }
            error?.let { Text(it.asString(), Modifier.padding(horizontal = 8.dp), color = MaterialTheme.colorScheme.error) }
        }
    }
}
