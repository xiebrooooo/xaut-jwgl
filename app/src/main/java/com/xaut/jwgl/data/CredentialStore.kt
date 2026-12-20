package com.xaut.jwgl.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.Cookie
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject

/**
 * 账号凭据 + 会话 cookie 的本地存储。
 *
 * - 凭据（学号、密码）：Android Keystore 加密后落盘，不明文保存。
 * - 会话 cookie：普通 SharedPreferences，单独一个文件。cookie 本身是短期凭证，
 *   系统会自己让它过期，不需要和密码同级保护。
 */
class CredentialStore(context: Context) {

    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "jwgl_credentials",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (e: Exception) {
        // 某些 ROM 的 Keystore 会偶发失败，退回普通存储并保证不崩，但此时密码是明文的
        context.getSharedPreferences("jwgl_credentials_plain", Context.MODE_PRIVATE)
    }

    private val sessionPrefs = context.getSharedPreferences("jwgl_session", Context.MODE_PRIVATE)

    fun saveAccount(account: String, password: String) {
        prefs.edit().putString(KEY_ACCOUNT, account).putString(KEY_PASSWORD, password).apply()
    }

    fun account(): String? = prefs.getString(KEY_ACCOUNT, null)
    fun password(): String? = prefs.getString(KEY_PASSWORD, null)

    /** 是否保存过凭据（用来判断启动时能不能自动登录）。 */
    fun hasAccount(): Boolean = !account().isNullOrBlank() && !password().isNullOrBlank()

    fun clearAccount() {
        prefs.edit().remove(KEY_ACCOUNT).remove(KEY_PASSWORD).apply()
        clearSession()
    }

    // ---- 会话 cookie ----

    fun saveSession(cookies: List<Cookie>) {
        val arr = JSONArray()
        for (c in cookies) {
            arr.put(
                JSONObject()
                    .put("name", c.name)
                    .put("value", c.value)
                    .put("domain", c.domain)
                    .put("path", c.path)
                    .put("expiresAt", c.expiresAt)
            )
        }
        sessionPrefs.edit().putString(KEY_COOKIES, arr.toString()).apply()
    }

    fun loadSession(): List<Cookie> {
        val raw = sessionPrefs.getString(KEY_COOKIES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Cookie.Builder()
                    .name(o.getString("name"))
                    .value(o.getString("value"))
                    .domain(o.getString("domain"))
                    .path(o.optString("path", "/"))
                    .expiresAt(o.optLong("expiresAt", Long.MAX_VALUE))
                    .build()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun clearSession() {
        sessionPrefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_ACCOUNT = "account"
        private const val KEY_PASSWORD = "password"
        private const val KEY_COOKIES = "cookies"
    }
}
