package com.studybuddy.app.ai

import android.graphics.Bitmap
import android.util.Base64
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.settings.Languages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.fold
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AI test mode: talks to Google's Gemini API directly with the learner's own key and the model
 * chosen in Settings (Gemma 4, Gemini, ...). Used only while a test key is set.
 */
@Singleton
class DirectGeminiService @Inject constructor(
    private val settings: SettingsRepository,
    private val testMode: TestModeStore,
) : AiService {

    override fun isConfigured(): Boolean = testMode.state.value.on

    private fun part(attachment: Attachment): JSONObject {
        val (mime, bytes) = when (attachment) {
            is Attachment.Image -> "image/jpeg" to ByteArrayOutputStream().also { attachment.bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
            is Attachment.Pdf -> "application/pdf" to attachment.bytes
        }
        return JSONObject().put("inlineData", JSONObject().put("mimeType", mime).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)))
    }

    private suspend fun body(history: List<ChatTurn>, message: String, attachment: Attachment?, json: Boolean): String {
        val user = settings.userNow()
        val system = SystemPrompt.withProfile(user.name, user.level, Languages.englishName(user.languageTag))
        val turns = history.filter { it.text.isNotBlank() }.map {
            GeminiDirect.Turn(if (it.fromUser) "user" else "model", listOf(JSONObject().put("text", it.text)))
        } + GeminiDirect.Turn("user", listOfNotNull(attachment?.let(::part), JSONObject().put("text", message)))
        return GeminiDirect.requestBody(system, turns, json)
    }

    /** Raw text chunks from Google, as they arrive. */
    private fun chunks(history: List<ChatTurn>, message: String, attachment: Attachment?, json: Boolean, model: String? = null): Flow<String> = flow {
        val mode = testMode.state.value
        if (!mode.on) throw AiNotConfiguredException()
        val bytes = body(history, message, attachment, json).toByteArray()
        val url = URL("$API/v1beta/models/${model ?: mode.model}:streamGenerateContent?alt=sse")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 120_000
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", mode.key)
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val status = conn.responseCode
            if (status !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw AiException(GeminiDirect.errorCode(status, err))
            }
            conn.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    currentCoroutineContext().ensureActive()
                    when (val e = GeminiDirect.parseLine(line)) {
                        is BuddyStream.Event.Text -> emit(e.text)
                        is BuddyStream.Event.Error -> throw AiException(e.code)
                        else -> Unit
                    }
                }
            }
        } catch (e: AiException) {
            throw e
        } catch (e: IOException) {
            throw AiException("offline")
        } finally {
            conn.disconnect()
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

    /** Settings → "Test this model": a short reply and how long it took. */
    suspend fun tryModel(model: String): Pair<String, Long> {
        val start = System.currentTimeMillis()
        val text = chunks(emptyList(), "Say hello to me in one short, friendly sentence.", null, json = false, model = model)
            .fold(StringBuilder()) { sb, s -> sb.append(s) }.toString().trim()
        return text to (System.currentTimeMillis() - start)
    }

    private companion object {
        const val API = "https://generativelanguage.googleapis.com"
    }
}
