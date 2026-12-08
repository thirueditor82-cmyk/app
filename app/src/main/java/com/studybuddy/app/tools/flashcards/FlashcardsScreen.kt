package com.studybuddy.app.tools.flashcards

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.tools.ToolTextField
import com.studybuddy.app.ui.components.ErrorCard
import com.studybuddy.app.ui.components.PillChip
import com.studybuddy.app.ui.components.PrimaryButton
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SecondaryButton
import com.studybuddy.app.ui.components.SectionLabel
import com.studybuddy.app.ui.components.TypingDots
import com.studybuddy.app.ui.theme.Sb
import com.studybuddy.app.ui.theme.SbTheme

/** Make decks from a topic or notes, then study with a flip card and "Know it / Still learning". */
@Composable
fun FlashcardsScreen(navigator: Navigator, vm: FlashcardsViewModel = hiltViewModel()) {
    val session by vm.session.collectAsStateWithLifecycle()
    val create by vm.create.collectAsStateWithLifecycle()
    val decks by vm.decks.collectAsStateWithLifecycle()
    BackHandler(enabled = session != null) { vm.closeSession() }

    val s = session
    ToolScaffold(s?.deckTitle ?: stringResource(R.string.tool_flashcards), onBack = { if (s != null) vm.closeSession() else navigator.back() }) {
        if (s == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(stringResource(R.string.from_topic), { vm.setFromNotes(false) }, selected = !create.fromNotes)
                PillChip(stringResource(R.string.from_notes), { vm.setFromNotes(true) }, selected = create.fromNotes)
            }
            ToolTextField(
                create.source, vm::setSource,
                stringResource(if (create.fromNotes) R.string.paste_notes else R.string.flashcard_topic),
                minLines = if (create.fromNotes) 5 else 1, singleLine = !create.fromNotes,
            )
            PrimaryButton(stringResource(R.string.make_flashcards), vm::generate, Modifier.fillMaxWidth(), enabled = create.source.isNotBlank() && !create.loading)
            if (create.loading) SbCard(Modifier.fillMaxWidth()) { TypingDots() }
            create.error?.let { ErrorCard(it, vm::generate) }

            if (decks.isNotEmpty()) SectionLabel(stringResource(R.string.my_decks))
            decks.forEach { d ->
                SbCard(onClick = { vm.study(d.id, d.title) }, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(d.title, style = MaterialTheme.typography.titleMedium, color = SbTheme.colors.text)
                            Text(
                                stringResource(R.string.deck_progress, d.known, d.total),
                                style = MaterialTheme.typography.bodySmall, color = SbTheme.colors.textMuted,
                            )
                        }
                        IconButton(onClick = { vm.delete(d.id) }) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.delete), tint = SbTheme.colors.textMuted)
                        }
                    }
                }
            }
        } else {
            StudyView(s, vm)
        }
    }
}

@Composable
private fun StudyView(s: StudySession, vm: FlashcardsViewModel) {
    val c = SbTheme.colors
    if (s.finished) {
        Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.round_done), style = MaterialTheme.typography.headlineSmall, color = c.text)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.round_summary, s.knownThisRound, s.cards.size),
                style = MaterialTheme.typography.bodyLarge, color = c.textMuted, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            PrimaryButton(stringResource(R.string.study_learning_again), { vm.study(s.deckId, s.deckTitle) }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            SecondaryButton(stringResource(R.string.reset_deck), vm::resetDeck, Modifier.fillMaxWidth())
        }
        return
    }
    val card = s.current ?: return
    Text(stringResource(R.string.card_x_of_y, s.index + 1, s.cards.size), style = MaterialTheme.typography.labelMedium, color = c.textMuted)
    LinearProgressIndicator(progress = { (s.index + 1f) / s.cards.size }, color = c.accent, trackColor = c.divider, modifier = Modifier.fillMaxWidth())

    // 3D flip: rotate around the Y axis; show the back once past 90°.
    val rotation by animateFloatAsState(if (s.flipped) 180f else 0f, tween(Sb.MotionMs + 150), label = "flip")
    val showBack = rotation > 90f
    Surface(
        onClick = vm::flip, shape = Sb.CardShape,
        color = if (showBack) c.accentTint else c.surface,
        border = BorderStroke(1.dp, if (showBack) c.accent else c.border),
        modifier = Modifier.fillMaxWidth().height(300.dp).padding(vertical = 8.dp)
            .semantics { role = Role.Button }
            .graphicsLayer { rotationY = rotation; cameraDistance = 12f * density },
    ) {
        Box(
            Modifier.fillMaxSize().padding(24.dp).graphicsLayer { if (showBack) rotationY = 180f },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (showBack) card.back else card.front,
                style = if (showBack) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.headlineSmall,
                color = c.text, textAlign = TextAlign.Center,
            )
        }
    }
    Text(
        stringResource(R.string.tap_to_flip), style = MaterialTheme.typography.bodySmall, color = c.textMuted,
        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton(stringResource(R.string.still_learning), { vm.answer(false) }, Modifier.weight(1f))
        PrimaryButton(stringResource(R.string.know_it), { vm.answer(true) }, Modifier.weight(1f))
    }
}
