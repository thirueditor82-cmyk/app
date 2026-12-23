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
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import android.widget.Toast
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studybuddy.app.BuildConfig
import com.studybuddy.app.R
import com.studybuddy.app.cloud.CloudBackup
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.focusguard.pin.PinDialog
import com.studybuddy.app.parent.PairingPanel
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

private enum class SettingsDialog { PROFILE, LANGUAGE, LEVEL, GOAL, BREAK, PIN_SET, PIN_MANAGE, PRIVACY, DELETE, ABOUT, SIGN_IN, DELETE_BACKUP, CLAUDE_NEED_ACCOUNT, CLAUDE_DISCONNECT, PARENT_PAIR }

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
    val account by vm.account.collectAsStateWithLifecycle()
    val backupPrefs by vm.backupPrefs.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var restoreCandidate by remember { mutableStateOf<CloudBackup?>(null) }
    val claudeLink by vm.claudeLink.collectAsStateWithLifecycle()
    val parentCount by vm.parentCount.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refreshParents() }
    var showClaudeLink by remember { mutableStateOf<String?>(null) }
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

        if (vm.cloudConfigured) {
            SectionLabel(stringResource(R.string.section_account))
            SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                if (!account.signedIn) {
                    SettingsRow(stringResource(R.string.acct_sign_in), stringResource(R.string.acct_signed_out), onClick = { dialog = SettingsDialog.SIGN_IN })
                } else {
                    SettingsRow(stringResource(R.string.acct_signed_in_as, account.email))
                    CardDivider()
                    SettingsSwitchRow(stringResource(R.string.backup_auto), backupPrefs.autoBackup, onChange = vm::setAutoBackup)
                    CardDivider()
                    // "Back up now" with the time of the last backup on the right.
                    SettingsRow(
                        stringResource(R.string.backup_now),
                        if (backupPrefs.lastBackupAt > 0) formatWhen(backupPrefs.lastBackupAt) else stringResource(R.string.backup_never),
                        onClick = { if (!busy) vm.backupNow() },
                    )
                    CardDivider()
                    SettingsRow(stringResource(R.string.backup_restore), onClick = { if (!busy) vm.findBackup { restoreCandidate = it } })
                    CardDivider()
                    SettingsRow(stringResource(R.string.backup_delete), onClick = { dialog = SettingsDialog.DELETE_BACKUP })
                    CardDivider()
                    SettingsRow(stringResource(R.string.acct_sign_out), onClick = vm::signOut)
                }
            }
            Text(
                stringResource(R.string.acct_body), style = MaterialTheme.typography.bodySmall, color = c.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }

        // AI test mode: try any model with your own Gemini key (works without Supabase).
        AiTestSection(vm) { action -> guarded(action) }

        if (vm.cloudConfigured) {
            // Parent: pair a parent's phone (Study Buddy Parent gets "limit reached" alerts).
            SectionLabel(stringResource(R.string.parent_section))
            SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                SettingsRow(
                    stringResource(R.string.parent_pair_another),
                    stringResource(if (parentCount > 0) R.string.parent_paired else R.string.parent_not_paired),
                    onClick = { guarded { dialog = SettingsDialog.PARENT_PAIR } },
                )
            }
        }

        if (vm.cloudConfigured) {
            // Claude: Study Buddy as a custom connector in the Claude app (phone or computer).
            SectionLabel(stringResource(R.string.claude_section))
            SbCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                when {
                    !account.signedIn -> SettingsRow(
                        stringResource(R.string.claude_connect), stringResource(R.string.claude_sign_in_first),
                        onClick = { dialog = SettingsDialog.CLAUDE_NEED_ACCOUNT },
                    )
                    claudeLink == null -> SettingsRow(
                        stringResource(R.string.claude_connect),
                        onClick = { if (!busy) guarded { vm.connectClaude { showClaudeLink = it } } },
                    )
                    else -> {
                        SettingsRow(stringResource(R.string.claude_show_link), stringResource(R.string.claude_connected), onClick = { showClaudeLink = claudeLink })
                        CardDivider()
                        SettingsRow(stringResource(R.string.claude_disconnect), onClick = { dialog = SettingsDialog.CLAUDE_DISCONNECT })
                    }
                }
            }
            Text(
                stringResource(R.string.claude_body), style = MaterialTheme.typography.bodySmall, color = c.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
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
        SettingsDialog.LEVEL -> LevelDialog(user.level, onSave = { vm.setProfile(user.name, it); dialog = null }, onDismiss = { dialog = null })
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
        SettingsDialog.SIGN_IN -> SignInDialog(busy, onSubmit = vm::signIn, onDone = { dialog = null })
        SettingsDialog.DELETE_BACKUP -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = c.surface,
            title = { Text(stringResource(R.string.backup_delete)) },
            text = { Text(stringResource(R.string.backup_delete_confirm), color = c.text) },
            confirmButton = { SbTextButton(stringResource(R.string.delete), { vm.deleteBackup(); dialog = null }, color = c.error) },
            dismissButton = { SbTextButton(stringResource(R.string.cancel), { dialog = null }) },
        )
        SettingsDialog.CLAUDE_NEED_ACCOUNT -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = c.surface,
            title = { Text(stringResource(R.string.claude_connect)) },
            text = { Text(stringResource(R.string.claude_need_account), color = c.text) },
            confirmButton = { SbTextButton(stringResource(R.string.acct_sign_in), { dialog = SettingsDialog.SIGN_IN }) },
            dismissButton = { SbTextButton(stringResource(R.string.cancel), { dialog = null }) },
        )
        SettingsDialog.PARENT_PAIR -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = c.surface,
            title = { Text(stringResource(R.string.pair_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.pair_body), style = MaterialTheme.typography.bodyMedium, color = c.textMuted)
                    Spacer(Modifier.height(16.dp))
                    PairingPanel(
                        studentName = user.name, alreadyPaired = parentCount,
                        onPaired = { vm.parentPaired(); dialog = null },
                    )
                }
            },
            confirmButton = { SbTextButton(stringResource(R.string.close), { dialog = null }) },
        )
        SettingsDialog.CLAUDE_DISCONNECT -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = c.surface,
            title = { Text(stringResource(R.string.claude_disconnect)) },
            text = { Text(stringResource(R.string.claude_disconnect_confirm), color = c.text) },
            confirmButton = { SbTextButton(stringResource(R.string.claude_disconnect), { vm.disconnectClaude(); dialog = null }, color = c.error) },
            dismissButton = { SbTextButton(stringResource(R.string.cancel), { dialog = null }) },
        )
        null -> Unit
    }

    showClaudeLink?.let { url -> ClaudeLinkDialog(url, onDismiss = { showClaudeLink = null }) }

    // Restoring replaces this phone's chats, flashcards, exams and plan: confirm, then the parent PIN.
    restoreCandidate?.let { b ->
        AlertDialog(
            onDismissRequest = { restoreCandidate = null }, containerColor = c.surface,
            title = { Text(stringResource(R.string.backup_restore)) },
            text = { Text(stringResource(R.string.backup_restore_confirm, formatWhen(b.updatedAt.toEpochMilli())), color = c.text) },
            confirmButton = { SbTextButton(stringResource(R.string.backup_restore), { restoreCandidate = null; guarded { vm.restore(b) } }, color = c.error) },
            dismissButton = { SbTextButton(stringResource(R.string.cancel), { restoreCandidate = null }) },
        )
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

private fun formatWhen(millis: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(millis))

/** Email + password, with "Create account" and "Sign in". Messages (wrong password, check email) show inside. */
@Composable
private fun SignInDialog(
    busy: Boolean,
    onSubmit: (email: String, password: String, create: Boolean, onResult: (String?) -> Unit) -> Unit,
    onDone: () -> Unit,
) {
    val c = SbTheme.colors
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    fun submit(create: Boolean) {
        message = null
        onSubmit(email, password, create) { result -> if (result == null) onDone() else message = result }
    }
    AlertDialog(
        onDismissRequest = onDone, containerColor = c.surface,
        title = { Text(stringResource(R.string.section_account)) },
        text = {
            Column {
                Text(stringResource(R.string.acct_body), style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                OutlinedTextField(
                    email, { email = it.take(120) }, singleLine = true, label = { Text(stringResource(R.string.acct_email)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    colors = sbTextFieldColors(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                OutlinedTextField(
                    password, { password = it.take(72) }, singleLine = true, label = { Text(stringResource(R.string.acct_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    colors = sbTextFieldColors(), modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.text, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = { SbTextButton(stringResource(R.string.acct_sign_in), { if (!busy) submit(create = false) }) },
        dismissButton = {
            Row {
                SbTextButton(stringResource(R.string.cancel), onDone, color = c.textMuted)
                SbTextButton(stringResource(R.string.acct_create), { if (!busy) submit(create = true) })
            }
        },
    )
}

/** The private connector link, a Copy button and the steps to add it in Claude. */
@Composable
private fun ClaudeLinkDialog(url: String, onDismiss: () -> Unit) {
    val c = SbTheme.colors
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copied = stringResource(R.string.claude_copied)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = c.surface,
        title = { Text(stringResource(R.string.claude_link_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.claude_link_steps), style = MaterialTheme.typography.bodyMedium, color = c.text)
                SelectionContainer {
                    Text(
                        url, style = MaterialTheme.typography.bodySmall, color = c.text,
                        modifier = Modifier.padding(top = 12.dp).fillMaxWidth()
                            .background(c.accentTint, RoundedCornerShape(8.dp)).padding(10.dp),
                    )
                }
                Text(stringResource(R.string.claude_link_private), style = MaterialTheme.typography.bodySmall, color = c.textMuted, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            SbTextButton(stringResource(R.string.claude_copy), {
                clipboard.setText(AnnotatedString(url))
                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
            })
        },
        dismissButton = { SbTextButton(stringResource(R.string.ok), onDismiss, color = c.textMuted) },
    )
}
