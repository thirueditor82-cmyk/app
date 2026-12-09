package com.studybuddy.app.focusguard.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.R
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.focusguard.FocusPermissions
import com.studybuddy.app.focusguard.pin.PinDialog
import com.studybuddy.app.focusguard.pomodoro.PomodoroPhase
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.navigation.Routes
import com.studybuddy.app.onboarding.sbTextFieldColors
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.ui.components.CardDivider
import com.studybuddy.app.ui.components.OnResume
import com.studybuddy.app.ui.components.PillChip
import com.studybuddy.app.ui.components.PrimaryButton
import com.studybuddy.app.ui.components.RingProgress
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SbTextButton
import com.studybuddy.app.ui.components.SecondaryButton
import com.studybuddy.app.ui.components.SectionLabel
import com.studybuddy.app.ui.components.SettingsRow
import com.studybuddy.app.ui.components.SettingsSwitchRow
import com.studybuddy.app.ui.components.UsageBar
import com.studybuddy.app.ui.theme.SbTheme

/** Focus Guard settings: on/off, distracting apps with limits, breaks, study time and Pomodoro. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusGuardScreen(navigator: Navigator, vm: FocusGuardViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val c = SbTheme.colors
    val focus by vm.focus.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val perms by vm.perms.collectAsStateWithLifecycle()
    val hasPin by vm.hasPin.collectAsStateWithLifecycle()
    val unlocked by vm.unlocked.collectAsStateWithLifecycle()
    val timer by vm.timer.collectAsStateWithLifecycle()

    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var editing by remember { mutableStateOf<AppRow?>(null) }
    var picking by remember { mutableStateOf(false) }

    OnResume { vm.refresh() }

    /** Changes that loosen Focus Guard need the parent PIN (if one is set). */
    fun guarded(action: () -> Unit) { if (hasPin && !unlocked) pendingAction = action else action() }

    ToolScaffold(stringResource(R.string.focus_guard), navigator::back) {
        // Master switch + permissions
        SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            SettingsSwitchRow(
                stringResource(R.string.focus_guard),
                checked = focus.enabled && perms.granted,
                subtitle = stringResource(
                    when {
                        focus.enabled && perms.granted -> R.string.focus_on_sub
                        focus.enabled -> R.string.focus_needs_perm_sub
                        else -> R.string.focus_off_sub
                    },
                ),
                onChange = { on ->
                    if (on) {
                        vm.setEnabled(true)
                        // Focus Guard can't run without both permissions: take the learner straight to the missing one.
                        when {
                            !perms.usage -> context.startActivity(FocusPermissions.usageAccessIntent())
                            !perms.overlay -> context.startActivity(FocusPermissions.overlayIntent(context))
                        }
                    } else {
                        guarded { vm.setEnabled(false) }
                    }
                },
            )
            if (!perms.usage) {
                CardDivider()
                SettingsRow(stringResource(R.string.perm_usage_title), stringResource(R.string.allow), onClick = {
                    context.startActivity(FocusPermissions.usageAccessIntent())
                })
            }
            if (!perms.overlay) {
                CardDivider()
                SettingsRow(stringResource(R.string.perm_overlay_title), stringResource(R.string.allow), onClick = {
                    context.startActivity(FocusPermissions.overlayIntent(context))
                })
            }
            if (!perms.battery) {
                CardDivider()
                SettingsRow(stringResource(R.string.keep_running_title), stringResource(R.string.allow), onClick = {
                    runCatching { context.startActivity(FocusPermissions.batteryIntent(context)) }
                })
            }
        }

        // Distracting apps
        SectionLabel(stringResource(R.string.distracting_apps))
        SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            if (rows.isEmpty()) {
                Text(
                    stringResource(R.string.no_apps_yet), style = MaterialTheme.typography.bodyMedium, color = c.textMuted,
                    modifier = Modifier.padding(16.dp),
                )
            }
            rows.forEachIndexed { i, row ->
                if (i > 0) CardDivider()
                Row(
                    Modifier.fillMaxWidth().clickable { guarded { editing = row } }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(row.pkg, vm)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text(row.label, style = MaterialTheme.typography.bodyLarge, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${Dates.minutesLabel(row.usedMinutes)} / ${Dates.minutesLabel(row.limitMinutes)}",
                                style = MaterialTheme.typography.bodySmall, color = c.textMuted,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        UsageBar(row.usedMinutes.toFloat() / row.limitMinutes.coerceAtLeast(1), over = row.usedMinutes >= row.limitMinutes)
                    }
                }
            }
            CardDivider()
            SettingsRow(stringResource(R.string.add_apps), icon = Icons.Outlined.Add, onClick = { vm.loadInstalled(); picking = true }, trailing = {})
        }

        // Pomodoro
        SectionLabel(stringResource(R.string.pomodoro))
        SbCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                RingProgress(timer.progress, size = 200.dp, track = c.divider) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Dates.countdown(timer.remainingMs), style = MaterialTheme.typography.headlineLarge, color = c.text)
                        Text(
                            stringResource(if (timer.phase == PomodoroPhase.STUDY) R.string.study_session else R.string.short_break),
                            style = MaterialTheme.typography.bodySmall, color = c.textMuted,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = vm::resetTimer) { Icon(Icons.Outlined.Refresh, stringResource(R.string.reset), tint = c.textMuted) }
                    PrimaryButton(
                        stringResource(if (timer.running) R.string.pause else R.string.start),
                        onClick = { if (timer.running) vm.pauseTimer() else vm.startTimer() },
                        icon = if (timer.running) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    )
                    IconButton(onClick = vm::skipTimer) { Icon(Icons.Outlined.SkipNext, stringResource(R.string.skip), tint = c.textMuted) }
                }
                Text(
                    stringResource(R.string.sessions_done, timer.sessionsDone),
                    style = MaterialTheme.typography.bodySmall, color = c.textMuted, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        // Breaks
        SectionLabel(stringResource(R.string.breaks))
        SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            SettingsSwitchRow(
                stringResource(R.string.break_reminder), checked = focus.breakEnabled,
                subtitle = stringResource(R.string.break_reminder_sub, focus.breakEveryMinutes, focus.breakLengthMinutes),
                onChange = { on -> if (on) vm.update { it.copy(breakEnabled = true) } else guarded { vm.update { it.copy(breakEnabled = false) } } },
            )
            if (focus.breakEnabled) {
                CardDivider()
                ChipRow(stringResource(R.string.every), listOf(30, 45, 60, 90), focus.breakEveryMinutes) { m ->
                    if (m < focus.breakEveryMinutes) vm.update { it.copy(breakEveryMinutes = m) } else guarded { vm.update { it.copy(breakEveryMinutes = m) } }
                }
                ChipRow(stringResource(R.string.break_length), listOf(5, 10, 15), focus.breakLengthMinutes) { m ->
                    if (m > focus.breakLengthMinutes) vm.update { it.copy(breakLengthMinutes = m) } else guarded { vm.update { it.copy(breakLengthMinutes = m) } }
                }
            }
        }

        // Total daily limit
        SectionLabel(stringResource(R.string.daily_phone_limit))
        SbCard(Modifier.fillMaxWidth()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 60, 120, 180, 240, 300).forEach { m ->
                    PillChip(
                        if (m == 0) stringResource(R.string.off) else Dates.minutesLabel(m),
                        onClick = {
                            val stricter = m != 0 && (focus.totalLimitMinutes == 0 || m < focus.totalLimitMinutes)
                            if (stricter) vm.update { it.copy(totalLimitMinutes = m) } else guarded { vm.update { it.copy(totalLimitMinutes = m) } }
                        },
                        selected = focus.totalLimitMinutes == m,
                    )
                }
            }
        }

        // Study time schedule
        SectionLabel(stringResource(R.string.study_time))
        SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            SettingsSwitchRow(
                stringResource(R.string.study_time_lock), checked = focus.studyTimeEnabled,
                subtitle = stringResource(R.string.study_time_sub),
                onChange = { on -> if (on) vm.update { it.copy(studyTimeEnabled = true) } else guarded { vm.update { it.copy(studyTimeEnabled = false) } } },
            )
            if (focus.studyTimeEnabled) {
                CardDivider()
                SettingsRow(stringResource(R.string.starts), Dates.clock(focus.studyStartMinute), onClick = {
                    guarded {
                        TimePickerDialog(context, { _, h, m -> vm.update { it.copy(studyStartMinute = h * 60 + m) } },
                            focus.studyStartMinute / 60, focus.studyStartMinute % 60, true).show()
                    }
                })
                CardDivider()
                SettingsRow(stringResource(R.string.ends), Dates.clock(focus.studyEndMinute), onClick = {
                    guarded {
                        TimePickerDialog(context, { _, h, m -> vm.update { it.copy(studyEndMinute = h * 60 + m) } },
                            focus.studyEndMinute / 60, focus.studyEndMinute % 60, true).show()
                    }
                })
            }
        }

        SbTextButton(stringResource(R.string.how_focus_guard_works), { navigator.open(Routes.FOCUS_INFO) })
    }

    pendingAction?.let { action ->
        PinDialog(
            title = stringResource(R.string.enter_parent_pin),
            verify = vm::verifyPin,
            onSuccess = { pendingAction = null; action() },
            onDismiss = { pendingAction = null },
        )
    }
    editing?.let { row ->
        LimitDialog(row, onSave = { vm.setLimit(row.pkg, row.label, it); editing = null }, onRemove = { vm.removeApp(row.pkg); editing = null }, onDismiss = { editing = null })
    }
    if (picking) {
        AppPickerDialog(vm, onPick = { app ->
            picking = false
            vm.setLimit(app.packageName, app.label, 60)
            editing = AppRow(app.packageName, app.label, 60, 0) // let the learner choose the limit right away
        }, onDismiss = { picking = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(label: String, options: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = SbTheme.colors.text)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { m -> PillChip(Dates.minutesLabel(m), { onSelect(m) }, selected = m == selected) }
        }
    }
}

@Composable
private fun AppIcon(pkg: String, vm: FocusGuardViewModel, size: Int = 36) {
    val icon by produceState<ImageBitmap?>(null, pkg) { value = vm.icon(pkg) }
    val bitmap = icon
    if (bitmap != null) Image(bitmap, null, Modifier.size(size.dp).clip(RoundedCornerShape(10.dp)))
    else Box(Modifier.size(size.dp).clip(RoundedCornerShape(10.dp)).background(SbTheme.colors.divider))
}

@Composable
private fun LimitDialog(row: AppRow, onSave: (Int) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var minutes by remember { mutableFloatStateOf(row.limitMinutes.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SbTheme.colors.surface,
        title = { Text(row.label) },
        text = {
            Column {
                Text(stringResource(R.string.daily_limit_x, Dates.minutesLabel(minutes.toInt())), color = SbTheme.colors.text)
                Slider(
                    value = minutes, onValueChange = { minutes = (it / 5).toInt() * 5f },
                    valueRange = 5f..240f, steps = 46,
                    colors = SliderDefaults.colors(thumbColor = SbTheme.colors.accent, activeTrackColor = SbTheme.colors.accent),
                )
                SbTextButton(stringResource(R.string.remove_app), onRemove, color = SbTheme.colors.error)
            }
        },
        confirmButton = { SbTextButton(stringResource(R.string.save), { onSave(minutes.toInt()) }) },
        dismissButton = { SbTextButton(stringResource(R.string.cancel), onDismiss) },
    )
}

@Composable
private fun AppPickerDialog(vm: FocusGuardViewModel, onPick: (com.studybuddy.app.focusguard.usage.InstalledApp) -> Unit, onDismiss: () -> Unit) {
    val apps by vm.installed.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SbTheme.colors.surface,
        title = { Text(stringResource(R.string.pick_distracting_app)) },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    query, { query = it }, singleLine = true, placeholder = { Text(stringResource(R.string.search_apps)) },
                    colors = sbTextFieldColors(), modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(apps.filter { query.isBlank() || it.label.contains(query, true) }, key = { it.packageName }) { app ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(app) }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(app.packageName, vm, 32)
                            Spacer(Modifier.width(12.dp))
                            Text(app.label, color = SbTheme.colors.text, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { SbTextButton(stringResource(R.string.cancel), onDismiss) },
    )
}
