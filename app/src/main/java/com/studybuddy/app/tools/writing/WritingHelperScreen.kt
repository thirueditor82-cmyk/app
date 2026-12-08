package com.studybuddy.app.tools.writing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.tools.AiOutput
import com.studybuddy.app.tools.AiToolViewModel
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.tools.ToolTextField
import com.studybuddy.app.ui.components.PillChip
import com.studybuddy.app.ui.components.PrimaryButton
import com.studybuddy.app.ui.components.SecondaryButton

private enum class WritingMode(val label: Int, val hint: Int) {
    BRAINSTORM(R.string.mode_brainstorm, R.string.hint_brainstorm),
    OUTLINE(R.string.mode_outline, R.string.hint_outline),
    GRAMMAR(R.string.mode_grammar, R.string.hint_grammar),
    CLARITY(R.string.mode_clarity, R.string.hint_clarity),
}

/** Brainstorm ideas, make outlines, fix grammar and improve clarity. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WritingHelperScreen(navigator: Navigator, vm: AiToolViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var mode by rememberSaveable { mutableStateOf(WritingMode.BRAINSTORM) }
    var text by rememberSaveable { mutableStateOf("") }

    fun prompt(): String = when (mode) {
        WritingMode.BRAINSTORM -> "Help me brainstorm ideas for this piece of writing. Give 6 to 8 varied ideas as bullets, " +
            "each with a one-line angle, then ask which one I like.\n\nTopic / assignment: $text"
        WritingMode.OUTLINE -> "Make a clear outline for this piece of writing: introduction, 3 to 5 body sections with " +
            "bullet points for what to cover, and a conclusion. Keep it simple.\n\nTopic / assignment: $text"
        WritingMode.GRAMMAR -> "Fix the grammar, spelling and punctuation in my text. First show the corrected text, then " +
            "a short list of what you changed and why, so I learn. Keep my voice and meaning.\n\nMy text:\n$text"
        WritingMode.CLARITY -> "Help me make my text clearer and easier to read. Show an improved version, then 3 to 5 " +
            "tips explaining the changes. Keep my ideas and voice.\n\nMy text:\n$text"
    }

    ToolScaffold(stringResource(R.string.tool_writing), navigator::back) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WritingMode.entries.forEach { m -> PillChip(stringResource(m.label), { mode = m }, selected = mode == m) }
        }
        ToolTextField(text, { text = it }, stringResource(mode.hint), minLines = 5)
        PrimaryButton(
            stringResource(R.string.help_me_write), onClick = { vm.run(prompt()) },
            enabled = text.isNotBlank() && !state.loading, modifier = Modifier.fillMaxWidth(),
        )
        AiOutput(state, onRetry = vm::retry)
        if (state.output.isNotEmpty() && !state.loading) {
            SecondaryButton(
                stringResource(R.string.copy), onClick = { clipboard.setText(AnnotatedString(state.output)) },
                icon = Icons.Outlined.ContentCopy, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
