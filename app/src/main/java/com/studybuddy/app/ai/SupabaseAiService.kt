package com.studybuddy.app.ai

import android.graphics.Bitmap
import android.util.Base64
import com.studybuddy.app.cloud.CloudAuth
import com.studybuddy.app.cloud.CloudException
import com.studybuddy.app.cloud.SupabaseConfig
import com.studybuddy.app.cloud.SupabaseHttp
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.settings.Languages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.fold
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import javax.inject.Inject
import javax.inject.Singleton

/** A refusal or failure reported by Study Buddy's server (busy, limit, blocked, ...). */
class AiException(val code: String) : IOException(code)

/**
 * Gemini through Study Buddy's Supabase Edge Function "ask-buddy".
 * The Gemini API key is stored on Supabase, never in the app. The function only answers
 * signed-in users: a guest (anonymous) sign-in happens automatically when nobody is signed in.
 * Buddy's personality and the learner profile are added on the server (same as SystemPrompt.kt).
 */
@Singleton
class SupabaseAiService @Inject constructor(
    private val settings: SettingsRepository,
    private val auth: CloudAuth,
) : AiService {

    companion object {
        private val WORD = Regex("""\S+\s*|\s+""")
    }

    override fun isConfigured(): Boolean = SupabaseConfig.isConfigured

    private fun part(attachment: Attachment): JSONObject {
        val (mime, bytes) = when (attachment) {
            is Attachment.Image -> "image/jpeg" to ByteArrayOutputStream().also { attachment.bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
            is Attachment.Pdf -> "application/pdf" to attachment.bytes
        }
        return JSONObject().put("inlineData", JSONObject().put("mimeType", mime).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)))
    }

    private suspend fun requestBody(history: List<ChatTurn>, message: String, attachment: Attachment?, json: Boolean): String {
        val user = settings.userNow()
        val contents = JSONArray()
        // The server merges repeated roles and drops a leading Buddy turn, like Gemini needs.
        history.filter { it.text.isNotBlank() }.forEach { t ->
            contents.put(JSONObject().put("role", if (t.fromUser) "user" else "model").put("parts", JSONArray().put(JSONObject().put("text", t.text))))
        }
        val parts = JSONArray()
        attachment?.let { parts.put(part(it)) }
        parts.put(JSONObject().put("text", message))
        contents.put(JSONObject().put("role", "user").put("parts", parts))
        return JSONObject()
            .put("contents", contents)
            .put("profile", JSONObject().put("name", user.name).put("level", user.level).put("language", Languages.englishName(user.languageTag)))
            .put("json", json)
            .toString()
    }

    /** Raw text chunks from the server, as they arrive. */
    private fun chunks(history: List<ChatTurn>, message: String, attachment: Attachment?, json: Boolean): Flow<String> = flow {
        if (!isConfigured()) throw AiNotConfiguredException()
        val body = requestBody(history, message, attachment, json).toByteArray()
        var conn: HttpURLConnection? = null
        try {
            for (attempt in 0..1) {
                conn = SupabaseHttp.open("/functions/v1/ask-buddy", "POST", auth.accessToken(), mapOf("Content-Type" to "application/json"))
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
                if (conn.responseCode != 401 || attempt == 1) break
                conn.disconnect()
                auth.tokenRejected() // stale session: renew it and try once more
            }
            val c = conn!!
            if (c.responseCode !in 200..299) {
                val err = c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw AiException(runCatching { JSONObject(err).optString("error") }.getOrNull().orEmpty().ifBlank { "generic" })
            }
            c.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    currentCoroutineContext().ensureActive()
                    when (val e = BuddyStream.parse(line)) {
                        is BuddyStream.Event.Text -> emit(e.text)
                        is BuddyStream.Event.Error -> throw AiException(e.code)
                        BuddyStream.Event.Done -> return@useLines
                        null -> Unit
                    }
                }
            }
        } catch (e: CloudException) {
            throw if (e.code == "not_configured") AiNotConfiguredException() else e
        } finally {
            conn?.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    override fun streamChat(history: List<ChatTurn>, message: String, attachment: Attachment?): Flow<String> = flow {
        chunks(history, message, attachment, json = false).collect { emitWords(it) }
    }

    override fun stream(prompt: String, attachment: Attachment?): Flow<String> = flow {
        chunks(emptyList(), prompt, attachment, json = false).collect { emitWords(it) }
    }

    override suspend fun generate(prompt: String, attachment: Attachment?, json: Boolean): String =
        chunks(emptyList(), prompt, attachment, json).fold(StringBuilder()) { sb, s -> sb.append(s) }.toString()

    /** Splits a streamed chunk into words so the reply appears word by word. */
    private suspend fun FlowCollector<String>.emitWords(chunk: String) {
        for (match in WORD.findAll(chunk)) {
            emit(match.value)
            delay(14)
        }
    }
}
