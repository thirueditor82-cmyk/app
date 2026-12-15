package com.studybuddy.parent.cloud

import android.content.Context
import com.studybuddy.parent.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A failed cloud call with a short code the UI turns into a friendly message. */
class CloudException(val code: String, val status: Int = 0) : IOException(code)

/** One HTTP response: status code and body text. */
data class Reply(val status: Int, val body: String) {
    val ok get() = status in 200..299
}

/**
 * Talks to Study Buddy's Supabase project (the same one the student app uses).
 * The parent gets a private guest account on first use; its session is kept on this phone.
 */
class Cloud(context: Context) {
    private val url = BuildConfig.SUPABASE_URL.trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY
    private val prefs = context.getSharedPreferences("cloud_session", Context.MODE_PRIVATE)
    private val lock = Mutex()

    /** False in builds without the Supabase settings. */
    val isConfigured: Boolean get() = url.isNotBlank() && anonKey.isNotBlank()

    val userId: String? get() = prefs.getString("userId", null)

    /** Sends a request with this parent's token (made on first use). Retries once with a new token. */
    suspend fun call(path: String, method: String = "GET", body: String? = null): Reply {
        val r = send(path, method, body, accessToken())
        if (r.status != 401) return r
        prefs.edit().putLong("expiresAt", 0).apply()
        return send(path, method, body, accessToken())
    }

    /** A valid access token: kept, refreshed, or a new guest account. */
    private suspend fun accessToken(): String = lock.withLock {
        val access = prefs.getString("access", null)
        val refresh = prefs.getString("refresh", null)
        if (access != null && prefs.getLong("expiresAt", 0) - System.currentTimeMillis() > 60_000) return@withLock access
        if (refresh != null) {
            val r = send("/auth/v1/token?grant_type=refresh_token", "POST", JSONObject().put("refresh_token", refresh).toString())
            if (r.ok) return@withLock saveSession(r.body)
            if (r.status !in 400..499) throw CloudException("offline", r.status)
            // The session ended on the server. A new guest account loses the pairings, so say so.
            prefs.edit().clear().apply()
            throw CloudException("session_ended", r.status)
        }
        val r = send("/auth/v1/signup", "POST", """{"data":{}}""")
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
        saveSession(r.body)
    }

    private fun saveSession(body: String): String {
        val j = JSONObject(body)
        val access = j.getString("access_token")
        prefs.edit()
            .putString("access", access)
            .putString("refresh", j.getString("refresh_token"))
            .putLong("expiresAt", System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000)
            .putString("userId", j.getJSONObject("user").getString("id"))
            .apply()
        return access
    }

    private suspend fun send(path: String, method: String, body: String? = null, token: String? = null): Reply =
        withContext(Dispatchers.IO) {
            if (!isConfigured) throw CloudException("not_configured")
            val conn = (URL(url + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("apikey", anonKey)
                if (token != null) setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                if (body != null) {
                    val bytes = body.toByteArray()
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.setFixedLengthStreamingMode(bytes.size)
                    conn.outputStream.use { it.write(bytes) }
                }
                val status = conn.responseCode
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                Reply(status, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
            } catch (e: IOException) {
                throw CloudException("offline")
            } finally {
                conn.disconnect()
            }
        }

    companion object {
        @Volatile private var instance: Cloud? = null
        fun get(context: Context): Cloud =
            instance ?: synchronized(this) { instance ?: Cloud(context.applicationContext).also { instance = it } }
    }
}
