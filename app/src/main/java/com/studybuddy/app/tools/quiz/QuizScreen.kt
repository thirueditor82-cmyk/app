package com.studybuddy.app.tools.quiz

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.tools.ToolTextField
import com.studybuddy.app.ui.components.ErrorCard
import com.studybuddy.app.ui.components.MarkdownText
import com.studybuddy.app.ui.components.PillChip
import com.studybuddy.app.ui.components.PrimaryButton
import com.studybuddy.app.ui.components.RingProgress
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SecondaryButton
import com.studybuddy.app.ui.components.TypingDots
import com.studybuddy.app.ui.theme.Sb
import com.studybuddy.app.ui.theme.SbTheme

/** Topic + level + number of questions → one question at a time, with explanations and a final score. */
@Composable
fun QuizScreen(navigator: Navigator, vm: QuizViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    ToolScaffold(stringResource(R.string.tool_quiz), navigator::back) {
        AnimatedContent(
            targetState = s.phase,
            transitionSpec = { fadeIn(tween(Sb.MotionMs)) togetherWith fadeOut(tween(Sb.MotionMs)) },
            label = "quizPhase",
        ) { phase ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (phase) {
                    QuizPhase.SETUP -> QuizSetup(s, vm)
                    QuizPhase.LOADING -> SbCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.making_quiz), style = MaterialTheme.typography.bodyLarge, color = SbTheme.colors.text)
                        Spacer(Modifier.height(8.dp)); TypingDots()
                    }
                    QuizPhase.PLAYING -> QuizQuestionView(s, vm)
                    QuizPhase.FINISHED -> QuizResult(s, vm)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuizSetup(s: QuizUiState, vm: QuizViewModel) {
    ToolTextField(s.topic, vm::setTopic, stringResource(R.string.quiz_topic), singleLine = true)
    Text(stringResource(R.string.difficulty), style = MaterialTheme.typography.titleSmall, color = SbTheme.colors.text)
    val levels = listOf("Easy" to R.string.easy, "Medium" to R.string.medium, "Hard" to R.string.hard)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        levels.forEach { (key, label) -> PillChip(stringResource(label), { vm.setLevel(key) }, selected = s.level == key) }
    }
    Text(stringResource(R.string.questions_count), style = MaterialTheme.typography.titleSmall, color = SbTheme.colors.text)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(5, 10, 15).forEach { n -> PillChip("$n", { vm.setCount(n) }, selected = s.count == n) }
    }
    PrimaryButton(stringResource(R.string.start_quiz), vm::start, Modifier.fillMaxWidth(), enabled = s.topic.isNotBlank())
    s.error?.let { ErrorCard(it, onRetry = vm::start) }
}

@Composable
private fun QuizQuestionView(s: QuizUiState, vm: QuizViewModel) {
    val q = s.current ?: return
    val c = SbTheme.colors
    Text(
        stringResource(R.string.question_x_of_y, s.index + 1, s.questions.size),
        style = MaterialTheme.typography.labelMedium, color = c.textMuted,
    )
    LinearProgressIndicator(
        progress = { (s.index + 1f) / s.questions.size },
        color = c.accent, trackColor = c.divider, modifier = Modifier.fillMaxWidth(),
    )
    Text(q.question, style = MaterialTheme.typography.titleLarge, color = c.text, modifier = Modifier.padding(vertical = 8.dp))
    q.options.forEachIndexed { i, option ->
        val isAnswer = i == q.answerIndex
        val isSelected = s.selected == i
        val (border, bg) = when {
            s.checked && isAnswer -> c.accent to c.accentTint
            s.checked && isSelected -> c.error to c.surface
            isSelected -> c.accent to c.surface
            else -> c.border to c.surface
        }
        Surface(
            onClick = { vm.select(i) }, shape = Sb.ButtonShape, color = bg, border = BorderStroke(if (isSelected) 2.dp else 1.dp, border),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${'A' + i}", style = MaterialTheme.typography.titleSmall, color = c.accentDark)
                Spacer(Modifier.width(12.dp))
                Text(option, style = MaterialTheme.typography.bodyLarge, color = c.text, modifier = Modifier.weight(1f))
                if (s.checked && isAnswer) Icon(Icons.Outlined.CheckCircle, null, tint = c.accent)
                if (s.checked && isSelected && !isAnswer) Icon(Icons.Outlined.Cancel, null, tint = c.error)
            }
        }
    }
    if (s.checked) {
        val right = s.selected == q.answerIndex
        SbCard(Modifier.fillMaxWidth(), color = c.mint, borderColor = c.mintBorder) {
            Text(
                stringResource(if (right) R.string.correct else R.string.not_quite),
                style = MaterialTheme.typography.titleMedium, color = if (right) c.accentDark else c.text,
            )
            if (q.explanation.isNotBlank()) { Spacer(Modifier.height(4.dp)); MarkdownText(q.explanation) }
        }
        PrimaryButton(
            stringResource(if (s.index + 1 < s.questions.size) R.string.next_question else R.string.see_score),
            vm::next, Modifier.fillMaxWidth(),
        )
    } else {
        PrimaryButton(stringResource(R.string.check_answer), vm::check, Modifier.fillMaxWidth(), enabled = s.selected != null)
    }
}

@Composable
private fun QuizResult(s: QuizUiState, vm: QuizViewModel) {
    val c = SbTheme.colors
    val ratio = if (s.questions.isEmpty()) 0f else s.score.toFloat() / s.questions.size
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(16.dp))
        RingProgress(ratio, size = 180.dp, track = c.divider) {
            Text("${s.score}/${s.questions.size}", style = MaterialTheme.typography.headlineLarge, color = c.text)
        }
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(
                when { ratio >= 0.8f -> R.string.score_great; ratio >= 0.5f -> R.string.score_good; else -> R.string.score_keep_going },
            ),
            style = MaterialTheme.typography.titleLarge, color = c.text, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        PrimaryButton(stringResource(R.string.try_again), vm::retrySame, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        SecondaryButton(stringResource(R.string.new_quiz), vm::newQuiz, Modifier.fillMaxWidth())
    }
}
