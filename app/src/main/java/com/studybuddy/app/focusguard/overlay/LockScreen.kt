package com.studybuddy.app.focusguard.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.studybuddy.app.R
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.focusguard.LockReason
import com.studybuddy.app.focusguard.pin.PinPad
import com.studybuddy.app.ui.components.IconBadge
import com.studybuddy.app.ui.components.PrimaryButton
import com.studybuddy.app.ui.components.RingProgress
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SbTextButton
import com.studybuddy.app.ui.components.SecondaryButton
import com.studybuddy.app.ui.theme.SbTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** What the overlay shows. */
data class LockState(
    val reason: LockReason,
    val appLabel: String,
    val breakEveryMinutes: Int,
    val hasPin: Boolean,
    val shownAt: Long = System.currentTimeMillis(),
)

/** Full-screen, calm lock / break screen drawn over distracting apps. */
@Composable
fun LockScreen(
    state: LockState,
    onOpenStudyBuddy: () -> Unit,
    onGoHome: () -> Unit,
    onPin: suspend (String) -> Boolean,
) {
    val c = SbTheme.colors
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state) { while (true) { now = System.currentTimeMillis(); delay(500) } }

    // Ring target: end of the break, end of study time, or midnight for daily limits.
    val (endsAt, startedAt) = remember(state) { ringWindow(state) }
    val left = (endsAt - now).coerceAtLeast(0)
    val progress = if (endsAt > startedAt) left.toFloat() / (endsAt - startedAt) else 0f

    val tips = stringArrayResource(R.array.break_tips)
    var tipIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(8_000); tipIndex = (tipIndex + 1) % tips.size } }

    var askPin by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf<String?>(null) }
    val wrongPin = stringResource(R.string.wrong_pin)

    Column(
        Modifier.fillMaxSize().background(c.mint).verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = c.surface, border = BorderStroke(1.dp, c.mintBorder)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Shield, null, tint = c.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.focus_guard), style = MaterialTheme.typography.labelMedium, color = c.mintMuted)
            }
        }
        Spacer(Modifier.height(28.dp))
        Text(
            stringResource(if (state.reason is LockReason.StudyTime) R.string.lock_title_study else R.string.lock_title_break),
            style = MaterialTheme.typography.headlineLarge, color = c.text, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            lockMessage(state), style = MaterialTheme.typography.bodyLarge, color = c.mintMuted, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))

        AnimatedContent(askPin, label = "pin") { showPin ->
            if (showPin) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PinPad(stringResource(R.string.enter_parent_pin), pinError, onComplete = { pin ->
                        scope.launch { if (!onPin(pin)) pinError = wrongPin }
                    })
                    SbTextButton(stringResource(R.string.cancel), { askPin = false; pinError = null })
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RingProgress(progress, size = 220.dp, stroke = 12.dp, color = c.accent, track = c.mintBorder) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Dates.countdown(left), style = MaterialTheme.typography.headlineLarge, color = c.text)
                            Text(
                                stringResource(
                                    when (state.reason) {
                                        is LockReason.Break -> R.string.break_left
                                        is LockReason.StudyTime -> R.string.study_time_left
                                        else -> R.string.until_tomorrow
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall, color = c.mintMuted,
                            )
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    SbCard(Modifier.fillMaxWidth(), borderColor = c.mintBorder) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Outlined.WaterDrop, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.break_idea), style = MaterialTheme.typography.labelMedium, color = c.textMuted)
                                AnimatedContent(tipIndex, label = "tip") { i ->
                                    Text(tips.getOrElse(i) { "" }, style = MaterialTheme.typography.bodyMedium, color = c.text)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    PrimaryButton(stringResource(R.string.open_study_buddy), onOpenStudyBuddy, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(stringResource(R.string.go_home_screen), onGoHome, Modifier.fillMaxWidth())
                    if (state.hasPin) {
                        Spacer(Modifier.height(4.dp))
                        SbTextButton(stringResource(R.string.parent_unlock), { askPin = true }, color = c.mintMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun lockMessage(state: LockState): String = when (val r = state.reason) {
    is LockReason.AppLimit -> stringResource(R.string.lock_msg_app_limit, Dates.minutesLabel(r.limitMinutes), state.appLabel)
    is LockReason.TotalLimit -> stringResource(R.string.lock_msg_total_limit, Dates.minutesLabel(r.limitMinutes))
    is LockReason.StudyTime -> stringResource(R.string.lock_msg_study_time, Dates.clock(r.endMinuteOfDay), state.appLabel)
    is LockReason.Break -> stringResource(R.string.lock_msg_break, Dates.minutesLabel(state.breakEveryMinutes))
}

private fun ringWindow(state: LockState): Pair<Long, Long> {
    val zone = ZoneId.systemDefault()
    return when (val r = state.reason) {
        is LockReason.Break -> r.endsAtMillis to (r.endsAtMillis - r.lengthMinutes * 60_000L)
        is LockReason.StudyTime -> {
            val today = LocalDate.now()
            var end = today.atTime(LocalTime.of(r.endMinuteOfDay / 60 % 24, r.endMinuteOfDay % 60)).atZone(zone).toInstant().toEpochMilli()
            if (end <= state.shownAt) end += 24 * 3_600_000L
            end to state.shownAt
        }
        else -> {
            val midnight = LocalDate.now().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            midnight to state.shownAt
        }
    }
}
