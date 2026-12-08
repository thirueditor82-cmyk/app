package com.studybuddy.app.ai

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.settings.Languages
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gemini through the Firebase AI Logic SDK (Gemini Developer API backend).
 * The API key never appears in code: Firebase reads the project from google-services.json.
 */
@Singleton
class FirebaseAiService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) : AiService {

    companion object {
        const val MODEL = "gemini-2.5-flash"
        private const val PLACEHOLDER_PROJECT = "studybuddy-placeholder"
        private val WORD = Regex("""\S+\s*|\s+""")
    }

    override fun isConfigured(): Boolean = runCatching {
        val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
        app != null && app.options.projectId != PLACEHOLDER_PROJECT
    }.getOrDefault(false)

    /** Builds a model with the Study Buddy system instruction plus the learner's profile. */
    private suspend fun model(json: Boolean = false): GenerativeModel {
        if (!isConfigured()) throw AiNotConfiguredException()
        val user = settings.userNow()
        val instruction = SystemPrompt.withProfile(user.name, user.level, Languages.englishName(user.languageTag))
        return Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL,
            generationConfig = generationConfig {
                temperature = if (json) 0.4f else 0.7f
                if (json) responseMimeType = "application/json"
            },
            systemInstruction = content { text(instruction) },
        )
    }

    private fun userContent(text: String, attachment: Attachment?): Content = content(role = "user") {
        when (attachment) {
            is Attachment.Image -> image(attachment.bitmap)
            is Attachment.Pdf -> inlineData(attachment.bytes, "application/pdf")
            null -> Unit
        }
        text(text)
    }

    /** Gemini needs strictly alternating user/model turns that start with the user. */
    private fun historyContent(history: List<ChatTurn>): List<Content> {
        val merged = mutableListOf<ChatTurn>()
        for (turn in history.filter { it.text.isNotBlank() }) {
            val last = merged.lastOrNull()
            if (last != null && last.fromUser == turn.fromUser) {
                merged[merged.lastIndex] = last.copy(text = last.text + "\n\n" + turn.text)
            } else merged += turn
        }
        while (merged.isNotEmpty() && !merged.first().fromUser) merged.removeAt(0)
        if (merged.isNotEmpty() && merged.last().fromUser) merged.removeAt(merged.lastIndex)
        return merged.map { t -> content(role = if (t.fromUser) "user" else "model") { text(t.text) } }
    }

    override fun streamChat(history: List<ChatTurn>, message: String, attachment: Attachment?): Flow<String> = flow {
        val chat = model().startChat(historyContent(history))
        chat.sendMessageStream(userContent(message, attachment)).collect { response ->
            response.text?.let { emitWords(it) }
        }
    }

    override fun stream(prompt: String, attachment: Attachment?): Flow<String> = flow {
        model().generateContentStream(userContent(prompt, attachment)).collect { response ->
            response.text?.let { emitWords(it) }
        }
    }

    override suspend fun generate(prompt: String, attachment: Attachment?, json: Boolean): String =
        model(json).generateContent(userContent(prompt, attachment)).text.orEmpty()

    /** Splits a streamed chunk into words so the reply appears word by word. */
    private suspend fun kotlinx.coroutines.flow.FlowCollector<String>.emitWords(chunk: String) {
        for (match in WORD.findAll(chunk)) {
            emit(match.value)
            delay(14)
        }
    }
}
