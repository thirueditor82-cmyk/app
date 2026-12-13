package com.studybuddy.app.cloud

import com.studybuddy.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Study Buddy's Supabase project. Both values are public; CI builds them into the app. */
object SupabaseConfig {
    val url: String = BuildConfig.SUPABASE_URL.trimEnd('/')
    val anonKey: String = BuildConfig.SUPABASE_ANON_KEY
    val isConfigured: Boolean get() = url.isNotBlank() && anonKey.isNotBlank()
}

/** A failed cloud call with a short code the UI turns into a friendly message. */
class CloudException(val code: String, val status: Int = 0) : IOException(code)

/** One HTTP response: status code and body text. */
data class HttpReply(val status: Int, val body: String) {
    val ok get() = status in 200..299
}

/**
 * Tiny HTTP helper for Supabase's REST endpoints (plain HttpURLConnection, no extra library).
 * Always sends the public "apikey"; adds "Authorization: Bearer" only when there is a user token.
 */
object SupabaseHttp {
    suspend fun send(
        path: String,
        method: String = "GET",
        body: String? = null,
        token: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): HttpReply = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured) throw CloudException("not_configured")
        val conn = open(path, method, token, headers)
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
            HttpReply(status, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } catch (e: CloudException) {
            throw e
        } catch (e: IOException) {
            throw CloudException("offline")
        } finally {
            conn.disconnect()
        }
    }

    /** Opens a connection; the caller writes the body and reads the reply (used for streaming). */
    fun open(path: String, method: String, token: String?, headers: Map<String, String> = emptyMap()): HttpURLConnection =
        (URL(SupabaseConfig.url + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 90_000
            setRequestProperty("apikey", SupabaseConfig.anonKey)
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
}
