package space.webkombinat.MobileWebCamera.util

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 配信への接続制限。有効なとき、`http://IP:4747/?key=トークン` で接続したクライアントだけに映像を送る。
 * 受信側として最後に使った接続キーもここに保存する。
 */
@Singleton
class AccessTokenRepository @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("access", Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, true))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _token = MutableStateFlow(prefs.getString(KEY_TOKEN, null) ?: generate().also { save(it) })
    val token: StateFlow<String> = _token.asStateFlow()

    /** 受信モードで最後に入力した接続キー */
    var receiveKey: String
        get() = prefs.getString(KEY_RECEIVE, "") ?: ""
        set(value) = prefs.edit { putString(KEY_RECEIVE, value) }

    fun setEnabled(enabled: Boolean) {
        _enabled.value = enabled
        prefs.edit { putBoolean(KEY_ENABLED, enabled) }
    }

    fun regenerate() {
        val t = generate()
        save(t)
        _token.value = t
    }

    private fun save(token: String) = prefs.edit { putString(KEY_TOKEN, token) }

    private fun generate(): String {
        val rnd = SecureRandom()
        return String(CharArray(TOKEN_LENGTH) { ALPHABET[rnd.nextInt(ALPHABET.length)] })
    }

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_TOKEN = "token"
        const val KEY_RECEIVE = "receive_key"
        const val TOKEN_LENGTH = 10

        // 紛らわしい文字 (0/O, 1/l/I) を除く
        const val ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789"
    }
}
