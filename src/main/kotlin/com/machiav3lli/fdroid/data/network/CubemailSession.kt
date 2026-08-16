package com.machiav3lli.fdroid.data.network

import android.content.Context
import android.util.Log
import com.machiav3lli.fdroid.NeoApp
import com.machiav3lli.fdroid.data.CubeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * The signed-in Cubemail account for Cube AppHub. One account = one inbox = one
 * wallet (Cubemail's model). Downloads carry this account's bearer token so the
 * AppHub backend (which verifies the shared Cubemail JWT) authorises them.
 *
 * Tokens are persisted in private SharedPreferences and refreshed on demand.
 * The access token lives ~15 min; [refresh] swaps the rotating refresh token for
 * a fresh pair. Browsing the catalog needs no account — only installs do.
 */
object CubemailSession {
    private const val TAG = "CubemailSession"
    private const val PREFS = "cube_session"
    private const val K_ACCESS = "access_token"
    private const val K_REFRESH = "refresh_token"
    private const val K_EMAIL = "email"
    private const val K_HANDLE = "handle"
    private const val K_NAME = "display_name"
    private const val K_WALLET = "wallet_address"

    data class Account(
        val email: String,
        val handle: String,
        val displayName: String,
        val walletAddress: String,
    )

    private val prefs by lazy {
        NeoApp.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    /** Emits the current account (or null when signed out) for Compose UIs. */
    val account = MutableStateFlow(loadAccount())

    val accessToken: String? get() = prefs.getString(K_ACCESS, null)?.takeIf { it.isNotBlank() }
    private val refreshToken: String? get() = prefs.getString(K_REFRESH, null)?.takeIf { it.isNotBlank() }
    val isLoggedIn: Boolean get() = accessToken != null

    /** Authorization header value for AppHub download requests, or "" if none. */
    fun bearerHeader(): String = accessToken?.let { "Bearer $it" }.orEmpty()

    private fun loadAccount(): Account? {
        val email = prefs.getString(K_EMAIL, null) ?: return null
        if (accessToken == null) return null
        return Account(
            email = email,
            handle = prefs.getString(K_HANDLE, email.substringBefore('@')).orEmpty(),
            displayName = prefs.getString(K_NAME, "").orEmpty(),
            walletAddress = prefs.getString(K_WALLET, "").orEmpty(),
        )
    }

    private fun store(json: JSONObject) {
        val email = json.optString("email")
        prefs.edit()
            .putString(K_ACCESS, json.optString("access_token"))
            .putString(K_REFRESH, json.optString("refresh_token"))
            .apply {
                if (email.isNotBlank()) {
                    putString(K_EMAIL, email)
                    putString(K_HANDLE, email.substringBefore('@'))
                    putString(K_NAME, json.optString("display_name", email.substringBefore('@')))
                    putString(K_WALLET, json.optString("wallet_address"))
                }
            }
            .apply()
        account.value = loadAccount()
    }

    /** Only refresh the token pair (keeps the stored identity). */
    private fun storeTokens(json: JSONObject) {
        prefs.edit()
            .putString(K_ACCESS, json.optString("access_token"))
            .putString(K_REFRESH, json.optString("refresh_token"))
            .apply()
        account.value = loadAccount()
    }

    fun logout() {
        prefs.edit().clear().apply()
        account.value = null
    }

    /** Result of a login attempt. */
    data class LoginResult(val ok: Boolean, val error: String? = null)

    suspend fun login(handle: String, password: String): LoginResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("handle", handle.substringBefore('@').trim())
            .put("password", password)
            .put("device_label", "Cube AppHub")
        val (code, res) = post("${CubeConfig.CUBEMAIL_BASE}/auth/login", body, bearer = null)
        val token = res?.optString("access_token").orEmpty()
        if (code in 200..299 && token.isNotBlank()) {
            store(res!!)
            LoginResult(true)
        } else {
            val msg = res?.optString("detail")?.takeIf { it.isNotBlank() }
                ?: when (code) {
                    401, 400 -> "Wrong handle or password"
                    0 -> "Network error — check your connection"
                    else -> "Sign-in failed ($code)"
                }
            LoginResult(false, msg)
        }
    }

    /** Swap the refresh token for a fresh access token. Returns true on success. */
    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        val rt = refreshToken ?: return@withContext false
        val (code, res) = post(
            "${CubeConfig.CUBEMAIL_BASE}/auth/refresh",
            JSONObject().put("refresh_token", rt),
            bearer = null,
        )
        val token = res?.optString("access_token").orEmpty()
        when {
            code in 200..299 && token.isNotBlank() -> { storeTokens(res!!); true }
            code == 401 || code == 403             -> { logout(); false } // session revoked
            else                                   -> false               // transient
        }
    }

    private fun post(url: String, body: JSONObject, bearer: String?): Pair<Int, JSONObject?> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json")
                if (bearer != null) setRequestProperty("Authorization", "Bearer $bearer")
                doOutput = true
                outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use(BufferedReader::readText)
            code to text?.let { runCatching { JSONObject(it) }.getOrNull() }
        } catch (e: Exception) {
            Log.w(TAG, "POST $url failed: ${e.javaClass.simpleName} ${e.message}")
            0 to null
        } finally {
            conn?.disconnect()
        }
    }
}
