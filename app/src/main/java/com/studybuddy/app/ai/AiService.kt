package com.studybuddy.app.ai

import android.graphics.Bitmap
import kotlinx.coroutines.flow.Flow

/** A file the learner attached: a photo (camera/gallery) or a PDF. */
sealed interface Attachment {
    val label: String
    data class Image(val bitmap: Bitmap, override val label: String = "Photo") : Attachment
    data class Pdf(val bytes: ByteArray, override val label: String) : Attachment
}

/** One previous turn in a chat. */
data class ChatTurn(val fromUser: Boolean, val text: String)

/** Thrown when the app was built without the Supabase settings. */
class AiNotConfiguredException : IllegalStateException("Supabase is not configured")

/** Everything the app asks Gemini for goes through this interface (easy to fake in tests). */
interface AiService {
    /** True when the app was built with a Supabase project. */
    fun isConfigured(): Boolean

    /** Streams Buddy's reply for a chat, word by word. */
    fun streamChat(history: List<ChatTurn>, message: String, attachment: Attachment? = null): Flow<String>

    /** Streams a one-off answer (tools like Problem Solver, Summariser). */
    fun stream(prompt: String, attachment: Attachment? = null): Flow<String>

    /** Returns the full answer at once. With [json] = true, Gemini replies with raw JSON. */
    suspend fun generate(prompt: String, attachment: Attachment? = null, json: Boolean = false): String
}
