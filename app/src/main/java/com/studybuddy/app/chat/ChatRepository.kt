package com.studybuddy.app.chat

import com.studybuddy.app.core.data.db.ChatDao
import com.studybuddy.app.core.data.db.ConversationEntity
import com.studybuddy.app.core.data.db.MessageEntity
import javax.inject.Inject
import javax.inject.Singleton

/** Chats are stored only in the on-device Room database. */
@Singleton
class ChatRepository @Inject constructor(private val dao: ChatDao) {
    fun conversations() = dao.conversations()
    fun conversation(id: Long) = dao.conversation(id)
    fun messages(id: Long) = dao.messages(id)
    suspend fun messagesOnce(id: Long) = dao.messagesOnce(id)

    suspend fun create(title: String): Long {
        val now = System.currentTimeMillis()
        return dao.insertConversation(ConversationEntity(title = title, createdAt = now, updatedAt = now))
    }

    suspend fun add(conversationId: Long, fromUser: Boolean, text: String, attachmentLabel: String? = null) {
        val now = System.currentTimeMillis()
        dao.insertMessage(
            MessageEntity(
                conversationId = conversationId, role = if (fromUser) ROLE_USER else ROLE_MODEL,
                text = text, createdAt = now, attachmentLabel = attachmentLabel,
            ),
        )
        dao.touch(conversationId, now)
    }

    suspend fun rename(id: Long, title: String) = dao.rename(id, title)
    suspend fun delete(id: Long) = dao.delete(id)

    companion object {
        const val ROLE_USER = "user"
        const val ROLE_MODEL = "model"

        /** Fallback title: the first few words of the first message. */
        fun quickTitle(text: String): String {
            val clean = text.replace(Regex("\\s+"), " ").trim()
            return if (clean.length <= 40) clean else clean.take(40).substringBeforeLast(' ') + "…"
        }
    }
}
