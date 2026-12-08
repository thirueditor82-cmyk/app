package com.studybuddy.app.chat

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.app.ai.AiErrors
import com.studybuddy.app.ai.AiService
import com.studybuddy.app.ai.Attachment
import com.studybuddy.app.ai.ChatTurn
import com.studybuddy.app.core.data.db.ConversationEntity
import com.studybuddy.app.core.data.db.MessageEntity
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.focusguard.FocusGuardController
import com.studybuddy.app.focusguard.FocusStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** State that only lives while a reply is being produced. */
data class ReplyState(
    val streamingText: String? = null,
    val thinking: Boolean = false,
    val error: String? = null,
    val canRetry: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: ChatRepository,
    private val ai: AiService,
    private val focus: FocusGuardController,
    settings: SettingsRepository,
    handle: SavedStateHandle,
) : ViewModel() {

    private val conversationId = MutableStateFlow(handle.get<Long>("id")?.takeIf { it > 0 })
    val currentId: StateFlow<Long?> = conversationId.asStateFlow()

    val messages: StateFlow<List<MessageEntity>> = conversationId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repo.messages(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val title: StateFlow<String?> = conversationId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repo.conversation(id).map { it?.title } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val userName: StateFlow<String> = settings.user.map { it.name }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    // History drawer: all chats, filtered by the search box.
    val searchQuery = MutableStateFlow("")
    val history: StateFlow<List<ConversationEntity>> = combine(repo.conversations(), searchQuery) { list, q ->
        if (q.isBlank()) list else list.filter { it.title.contains(q.trim(), ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _reply = MutableStateFlow(ReplyState())
    val reply: StateFlow<ReplyState> = _reply.asStateFlow()

    private val _focusStatus = MutableStateFlow<FocusStatus?>(null)
    val focusStatus: StateFlow<FocusStatus?> = _focusStatus.asStateFlow()

    // The text field and pending attachment (Compose state for smooth typing).
    var input by mutableStateOf("")
    var attachment by mutableStateOf<Attachment?>(null)

    private var replyJob: Job? = null
    private var lastPrompt: Pair<String, Attachment?>? = null

    fun refreshFocusStatus() = viewModelScope.launch {
        _focusStatus.value = runCatching { focus.status() }.getOrNull()
    }

    fun open(id: Long) {
        stop()
        conversationId.value = id
        _reply.value = ReplyState()
    }

    fun newChat() {
        stop()
        conversationId.value = null
        input = ""
        attachment = null
        _reply.value = ReplyState()
    }

    fun delete(id: Long) = viewModelScope.launch {
        if (conversationId.value == id) newChat()
        repo.delete(id)
    }

    /** Sends the typed text (or [override], e.g. a quick-action chip). */
    fun send(override: String? = null) {
        if (replyJob?.isActive == true) return
        val att = if (override == null) attachment else null
        val typed = (override ?: input).trim()
        if (typed.isEmpty() && att == null) return
        val prompt = typed.ifEmpty {
            context.getString(if (att is Attachment.Pdf) com.studybuddy.app.R.string.default_pdf_prompt else com.studybuddy.app.R.string.default_photo_prompt)
        }
        if (override == null) { input = ""; attachment = null }

        replyJob = viewModelScope.launch {
            var id = conversationId.value
            val isNew = id == null
            if (id == null) {
                id = repo.create(ChatRepository.quickTitle(prompt))
                conversationId.value = id
            }
            repo.add(id, fromUser = true, text = prompt, attachmentLabel = att?.label)
            lastPrompt = prompt to att
            respond(id, prompt, att)
            if (isNew) nameChat(id, prompt)
        }
    }

    fun retry() {
        val (prompt, att) = lastPrompt ?: return
        val id = conversationId.value ?: return
        if (replyJob?.isActive == true) return
        replyJob = viewModelScope.launch { respond(id, prompt, att) }
    }

    fun stop() {
        replyJob?.cancel()
        replyJob = null
    }

    fun dismissError() = _reply.update { it.copy(error = null) }

    private suspend fun respond(id: Long, prompt: String, att: Attachment?) {
        _reply.value = ReplyState(thinking = true)
        val text = StringBuilder()
        try {
            val history = repo.messagesOnce(id).map { ChatTurn(it.role == ChatRepository.ROLE_USER, it.text) }
            ai.streamChat(history, prompt, att).collect { word ->
                text.append(word)
                _reply.value = ReplyState(streamingText = text.toString(), thinking = false)
            }
            if (text.isNotBlank()) repo.add(id, fromUser = false, text = text.toString().trim())
            _reply.value = ReplyState()
        } catch (e: CancellationException) {
            // Stopped by the learner: keep what Buddy said so far.
            if (text.isNotBlank()) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    repo.add(id, fromUser = false, text = text.toString().trim())
                }
            }
            _reply.value = ReplyState()
            throw e
        } catch (e: Exception) {
            if (text.isNotBlank()) repo.add(id, fromUser = false, text = text.toString().trim())
            _reply.value = ReplyState(error = AiErrors.message(context, e), canRetry = text.isBlank())
        }
    }

    /** Asks Gemini for a short title like "Photosynthesis basics" (keeps the quick title on failure). */
    private suspend fun nameChat(id: Long, prompt: String) {
        runCatching {
            val raw = ai.generate(
                "Give a short title (2 to 5 words) for a study chat that begins with this message. " +
                    "Use the same language as the message. Reply with the title only, no quotes or punctuation at the end.\n\n" +
                    "Message: \"$prompt\"",
            )
            val t = raw.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.trim('"', '*', '#', ' ', '.')
            if (!t.isNullOrBlank() && t.length <= 60) repo.rename(id, t)
        }
    }
}
