package com.studybuddy.app.ai

import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Picks where Buddy's answers come from: the learner's own key while AI test mode is on,
 * otherwise Study Buddy's server on Supabase.
 */
@Singleton
class BuddyAiService @Inject constructor(
    private val server: SupabaseAiService,
    private val direct: DirectGeminiService,
) : AiService {
    private val active: AiService get() = if (direct.isConfigured()) direct else server

    override fun isConfigured(): Boolean = direct.isConfigured() || server.isConfigured()
    override fun streamChat(history: List<ChatTurn>, message: String, attachment: Attachment?): Flow<String> =
        active.streamChat(history, message, attachment)
    override fun stream(prompt: String, attachment: Attachment?): Flow<String> = active.stream(prompt, attachment)
    override suspend fun generate(prompt: String, attachment: Attachment?, json: Boolean): String =
        active.generate(prompt, attachment, json)
}
