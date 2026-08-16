package com.machiav3lli.fdroid.data.network

import android.util.Log
import com.machiav3lli.fdroid.data.CubeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/** One app in the Cube AppHub catalog (subset of the backend's fields). */
data class AppHubApp(
    val slug: String,
    val name: String,
    val tagline: String,
    val description: String,
    val developer: String,
    val category: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val sizeBytes: Long,
    val hasIcon: Boolean,
    val available: Boolean,
    val downloadCount: Long,
) {
    /** Stable package id for the Room product/release keys. Real apps carry a
     *  package_name; fall back to a synthetic id derived from the slug. */
    val effectivePackageName: String
        get() = packageName.ifBlank { "org.cube.apphub.$slug" }
}

/**
 * Thin client for the public AppHub catalog. `GET /apphub/apps` needs no auth
 * (browsing is open); only the per-app download endpoint is Cubemail-gated.
 */
object AppHubApi {
    private const val TAG = "AppHubApi"

    suspend fun fetchApps(): List<AppHubApp> = withContext(Dispatchers.IO) {
        val obj = getJson(CubeConfig.appsUrl()) ?: return@withContext emptyList()
        val arr = obj.optJSONArray("apps") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parse) }
    }

    private fun parse(o: JSONObject): AppHubApp? {
        val slug = o.optString("slug").takeIf { it.isNotBlank() } ?: return null
        return AppHubApp(
            slug = slug,
            name = o.optString("name", slug),
            tagline = o.optString("tagline"),
            description = o.optString("description"),
            developer = o.optString("developer", "Egoras"),
            category = o.optString("category", "Apps"),
            packageName = o.optString("package_name"),
            versionName = o.optString("version_name"),
            versionCode = o.optLong("version_code", 0L),
            sizeBytes = o.optLong("size_bytes", 0L),
            hasIcon = o.optBoolean("has_icon", false),
            available = o.optBoolean("available", false),
            downloadCount = o.optLong("download_count", 0L),
        )
    }

    private fun getJson(url: String): JSONObject? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                Log.w(TAG, "GET $url -> $code")
                return null
            }
            val text = conn.inputStream.bufferedReader().use(BufferedReader::readText)
            runCatching { JSONObject(text) }.getOrNull()
        } catch (e: Exception) {
            Log.w(TAG, "GET $url failed: ${e.javaClass.simpleName} ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }
}
