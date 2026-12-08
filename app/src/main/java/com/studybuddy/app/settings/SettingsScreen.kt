package com.studybuddy.app.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.BuildConfig
import com.studybuddy.app.R
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.focusguard.pin.PinDialog
import com.studybuddy.app.focusguard.pin.SetPinDialog
import com.studybuddy.app.navigation.Navigator
import com.studybuddy.app.navigation.Routes
import com.studybuddy.app.onboarding.sbTextFieldColors
import com.studybuddy.app.tools.ToolScaffold
import com.studybuddy.app.ui.components.CardDivider
import com.studybuddy.app.ui.components.SbCard
import com.studybuddy.app.ui.components.SbSwitch
import com.studybuddy.app.ui.components.SbTextButton
import com.studybuddy.app.ui.components.SecondaryButton
import com.studybuddy.app.ui.components.SectionLabel
import com.studybuddy.app.ui.components.SettingsRow
import com.studybuddy.app.ui.components.SettingsSwitchRow
import com.studybuddy.app.ui.theme.SbTheme
import com.studybuddy.app.ui.theme.ThemeMode

private enum class SettingsDialog { PROFILE, LANGUAGE, LEVEL, GOAL, BREAK, PIN_SET, PIN_MANAGE, PRIVACY, DELETE, ABOUT }

/** Settings: profile card, then grouped cards (STUDY, APPEARANCE, FOCUS GUARD, MORE). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navigator: Navigator, vm: SettingsViewModel = hiltViewModel()) {
    val c = SbTheme.colors
    val user by vm.user.collectAsStateWithLifecycle()
    val focus by vm.focus.collectAsStateWithLifecycle()
    val hasPin by vm.hasPin.collectAsStateWithLifecycle()
    val streak by vm.streak.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    var pinThen by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun guarded(action: () -> Unit) { if (hasPin) pinThen = action else action() }

    ToolScaffold(stringResource(R.string.settings), navigator::back) {
        // Profile card
        SbCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) {
                    Text(
                        user.name.firstOrNull()?.uppercase() ?: "?",
                        style = MaterialTheme.typography.titleLarge, color = c.onAccent,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(user.name.ifBlank { stringResource(R.string.learner) }, style = MaterialTheme.typography.titleMedium, color = c.text)
                    Text(
                        listOfNotNull(user.level.ifBlank { null }, stringResource(R.string.streak_label, streak)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = c.textMuted,
                    )
                }
                SbTextButton(stringResource(R.string.edit), { dialog = SettingsDialog.PROFILE })
            }
        }

        SectionLabel(stringResource(R.string.section_study))
        SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            SettingsRow(stringResource(R.string.language), Languages.label(user.languageTag), onClick = { dialog = SettingsDialog.LANGUAGE })
            CardDivider()
            SettingsRow(stringResource(R.string.level), user.level.ifBlank { "—" }, onClick = { dialog = SettingsDialog.LEVEL })
            CardDivider()
            SettingsRow(stringResource(R.string.daily_goal), Dates.minutesLabel(user.dailyGoalMinutes), onClick = { dialog = SettingsDialog.GOAL })
        }

        SectionLabel(stringResource(R.string.section_appearance))
        SbCard(Modifier.fillMaxWidth()) {
            val modes = listOf(ThemeMode.LIGHT to R.string.light, ThemeMode.DARK to R.string.dark, ThemeMode.SYSTEM to R.string.system)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                modes.forEachIndexed { i, (mode, label) ->
                    SegmentedButton(
                        selected = user.themeMode == mode, onClick = { vm.setTheme(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = c.accentTint, activeContentColor = c.accentDark,
                            activeBorderColor = c.accent, inactiveBorderColor = c.border,
                            inactiveContainerColor = c.surface, inactiveContentColor = c.text,
                        ),
                    ) { Text(stringResource(label)) }
                }
            }
        }

        SectionLabel(stringResource(R.string.section_focus))
        SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            SettingsSwitchRow(stringResource(R.string.focus_guard), focus.enabled, onChange = { on ->
                if (on) vm.setFocusEnabled(true) else guarded { vm.setFocusEnabled(false) }
            })
            CardDivider()
            SettingsRow(stringResource(R.string.app_limits), onClick = { navigator.open(Routes.FOCUS) })
            CardDivider()
            SettingsRow(
                stringResource(R.string.break_reminder),
                if (focus.breakEnabled) stringResource(R.string.every_n_min, focus.breakEveryMinutes) else stringResource(R.string.off),
                onClick = { guarded { dialog = SettingsDialog.BREAK } },
            )
            CardDivider()
            SettingsRow(
                stringResource(R.string.parent_pin), stringResource(if (hasPin) R.string.on else R.string.off),
                onClick = { if (hasPin) guarded { dialog = SettingsDialog.PIN_MANAGE } else dialog = SettingsDialog.PIN_SET },
            )
        }

        SectionLabel(stringResource(R.string.section_more))
        SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
            SettingsSwitchRow(stringResource(R.string.study_reminders), user.remindersEnabled, onChange = { on ->
                if (on && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                vm.setReminders(on)
            })
            CardDivider()
            SettingsRow(stringResource(R.string.privacy_data), stringResource(R.string.stored_on_phone), onClick = { dialog = SettingsDialog.PRIVACY })
            CardDivider()
            SettingsRow(stringResource(R.string.about), "v${BuildConfig.VERSION_NAME}", onClick = { dialog = SettingsDialog.ABOUT })
        }
    }

    // ---------- Dialogs ----------
    when (dialog) {
        SettingsDialog.PROFILE -> ProfileDialog(user.name, onSave = { vm.setProfile(it, user.level); dialog = null }, onDismiss = { dialog = null })
        SettingsDialog.LANGUAGE -> ChoiceDialog(
            stringResource(R.string.language), Languages.all.map { it.tag to it.nativeName }, user.languageTag,
            onSelect = { vm.setLanguage(it); dialog = null }, onDismiss = { dialog = null },
        )
        SettingsDialog.LEVEL -> ChoiceDialog(
            stringResource(R.string.level), Levels.all.map { it to it }, user.level,
            onSelect = { vm.setProfile(user.name, it); dialog = null }, onDismiss = { dialog = null },
        )
        SettingsDialog.GOAL -> ChoiceDialog(
            stringResource(R.string.daily_goal), listOf(15, 30, 45, 60, 90, 120).map { it to Dates.minutesLabel(it) }, user.dailyGoalMinutes,
            onSelect = { vm.setGoal(it); dialog = null }, onDismiss = { dialog = null },
        )
        SettingsDialog.BREAK -> ChoiceDialog(
            stringResource(R.string.break_reminder), listOf(30, 45, 60, 90).map { it to stringResource(R.string.every_n_min, it) }, focus.breakEveryMinutes,
            onSelect = { vm.setBreakEvery(it); dialog = null }, onDismiss = { dialog = null },
        )
        SettingsDialog.PIN_SET -> SetPinDialog(onSet = { vm.setPin(it); dialog = null }, onDismiss = { dialog = null })
        SettingsDialog.PIN_MANAGE -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = c.surface,
            title = { Text(stringResource(R.string.parent_pin)) },
            text = { Text(stringResource(R.string.pin_explainer), color = c.textMuted) },
            confirmButton = { SbTextButton(stringResource(R.string.change_pin), { dialog = SettingsDialog.PIN_SET }) },
            dismissButton = { SbTextButton(stringResource(R.string.remove_pin), { vm.clearPin(); dialog = null }, color = c.error) },
        )
        SettingsDialog.PRIVACY -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = c.surface,
            title = { Text(stringResource(R.string.privacy_data)) },
            text = { Text(stringResource(R.string.privacy_body), color = c.text) },
            confirmButton = { SbTextButton(stringResource(R.string.ok), { dialog = null }) },
            dismissButton = { SbTextButton(stringResource(R.string.delete_all_data), { guarded { dialog = SettingsDialog.DELETE } }, color = c.error) },
        )
        SettingsDialog.DELETE -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = c.surface,
            title = { Text(stringResource(R.string.delete_all_data)) },
            text = { Text(stringResource(R.string.delete_all_confirm), color = c.text) },
            confirmButton = { SbTextButton(stringResource(R.string.delete), { vm.deleteAllData(); dialog = null }, color = c.error) },
            dismissButton = { SbTextButton(stringResource(R.string.cancel), { dialog = null }) },
        )
        SettingsDialog.ABOUT -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = c.surface,
            title = { Text(stringResource(R.string.app_name)) },
            text = { Text(stringResource(R.string.about_body, BuildConfig.VERSION_NAME), color = c.text) },
            confirmButton = { SbTextButton(stringResource(R.string.ok), { dialog = null }) },
        )
        null -> Unit
    }

    pinThen?.let { action ->
        PinDialog(
            stringResource(R.string.enter_parent_pin), verify = vm::verifyPin,
            onSuccess = { pinThen = null; action() }, onDismiss = { pinThen = null },
        )
    }
}

@Composable
private fun <T> ChoiceDialog(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, onDismiss: () -> Unit) {
    val c = SbTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = c.surface,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                items(options) { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onSelect(value) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = { onSelect(value) }, colors = RadioButtonDefaults.colors(selectedColor = c.accent))
                        Text(label, style = MaterialTheme.typography.bodyLarge, color = c.text)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { SbTextButton(stringResource(R.string.cancel), onDismiss) },
    )
}

@Composable
private fun ProfileDialog(name: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = SbTheme.colors.surface,
        title = { Text(stringResource(R.string.edit_profile)) },
        text = {
            OutlinedTextField(
                value, { value = it.take(40) }, singleLine = true, label = { Text(stringResource(R.string.your_name)) },
                colors = sbTextFieldColors(), modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        },
        confirmButton = { SbTextButton(stringResource(R.string.save), { onSave(value) }) },
        dismissButton = { SbTextButton(stringResource(R.string.cancel), onDismiss) },
    )
}
