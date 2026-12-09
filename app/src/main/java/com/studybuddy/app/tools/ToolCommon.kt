package com.studybuddy.app.tools

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.app.ai.AiErrors
import com.studybuddy.app.ai.AiService
import com.studybuddy.app.ai.Attachment
import com.studybuddy.app.onboarding.sbTextFieldColors
import com.studybuddy.app.ui.components.ErrorCard
import com.studybuddy.app.ui.components.MarkdownText
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SbTopBar
import com.studybuddy.app.ui.components.TypingDots
import com.studybuddy.app.ui.theme.Sb
import com.studybuddy.app.ui.theme.SbTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Same calm layout for every tool: back arrow + Lora title, then scrollable content. */
@Composable
fun ToolScaffold(
    title: String,
    onBack: () -> Unit,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        SbTopBar(title, onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll)
                .padding(horizontal = Sb.ScreenPadding).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun ToolTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    singleLine: Boolean = false,
) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, label = { Text(label) },
        minLines = minLines, singleLine = singleLine, maxLines = if (singleLine) 1 else 12,
        shape = Sb.ButtonShape, colors = sbTextFieldColors(),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Result area for streamed AI answers. */
@Composable
fun AiOutput(state: AiToolState, onRetry: (() -> Unit)? = null) {
    if (state.loading && state.output.isEmpty()) {
        SbCard(Modifier.fillMaxWidth()) { TypingDots() }
    }
    AnimatedVisibility(state.output.isNotEmpty(), enter = fadeIn()) {
        SbCard(Modifier.fillMaxWidth()) {
            MarkdownText(state.output)
            if (state.loading) { Spacer(Modifier.height(8.dp)); TypingDots() }
        }
    }
    state.error?.let { ErrorCard(it, onRetry) }
}

data class AiToolState(val output: String = "", val loading: Boolean = false, val error: String? = null)

/** Generic streaming helper shared by Problem Solver, Summariser, Exam Prep and Writing Helper. */
@HiltViewModel
class AiToolViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ai: AiService,
) : ViewModel() {
    private val _state = MutableStateFlow(AiToolState())
    val state: StateFlow<AiToolState> = _state.asStateFlow()
    private var job: Job? = null
    private var last: Pair<String, Attachment?>? = null

    fun run(prompt: String, attachment: Attachment? = null) {
        job?.cancel()
        last = prompt to attachment
        _state.value = AiToolState(loading = true)
        job = viewModelScope.launch {
            val sb = StringBuilder()
            try {
                ai.stream(prompt, attachment).collect { w ->
                    sb.append(w)
                    _state.value = AiToolState(output = sb.toString(), loading = true)
                }
                _state.value = AiToolState(output = sb.toString().trim())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = AiToolState(output = sb.toString(), error = AiErrors.message(context, e))
            }
        }
    }

    fun retry() { last?.let { (p, a) -> run(p, a) } }

    fun clear() { job?.cancel(); _state.value = AiToolState() }
}

/** Hands text from one tool to another (e.g. Summariser → Flashcards). In memory only. */
object NotesHandoff {
    private var pending: String? = null
    fun put(text: String) { pending = text }
    fun take(): String? = pending.also { pending = null }
}
