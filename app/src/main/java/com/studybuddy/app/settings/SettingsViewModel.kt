package com.studybuddy.app.settings

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.widget.Toast
import com.studybuddy.app.MainActivity
import com.studybuddy.app.R
import com.studybuddy.app.cloud.Account
import com.studybuddy.app.cloud.BackupPrefs
import com.studybuddy.app.cloud.BackupRepository
import com.studybuddy.app.cloud.BackupScheduler
import com.studybuddy.app.cloud.ClaudeConnector
import com.studybuddy.app.parent.ParentLink
import com.studybuddy.app.ai.AiErrors
import com.studybuddy.app.ai.DirectGeminiService
import com.studybuddy.app.ai.TestMode
import com.studybuddy.app.ai.TestModeStore
import com.studybuddy.app.cloud.CloudAuth
import com.studybuddy.app.cloud.CloudBackup
import com.studybuddy.app.cloud.CloudException
import com.studybuddy.app.cloud.SupabaseConfig
import com.studybuddy.app.core.data.db.AppDatabase
import com.studybuddy.app.core.data.db.StudyDao
import com.studybuddy.app.core.data.prefs.FocusSettings
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.core.data.prefs.UserSettings
import com.studybuddy.app.core.study.Streaks
import com.studybuddy.app.core.work.ReminderScheduler
import com.studybuddy.app.focusguard.FocusGuardController
import com.studybuddy.app.focusguard.pin.PinRepository
import com.studybuddy.app.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val pins: PinRepository,
    private val controller: FocusGuardController,
    private val db: AppDatabase,
    private val auth: CloudAuth,
    private val backups: BackupRepository,
    private val claude: ClaudeConnector,
    private val parents: ParentLink,
    private val testStore: TestModeStore,
    private val directAi: DirectGeminiService,
    studyDao: StudyDao,
) : ViewModel() {
    val user: StateFlow<UserSettings> = settings.user.stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())
    val focus: StateFlow<FocusSettings> = settings.focus.stateIn(viewModelScope, SharingStarted.Eagerly, FocusSettings())
    val hasPin: StateFlow<Boolean> = pins.hasPin.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val streak: StateFlow<Int> = studyDao.all().map { Streaks.current(it, LocalDate.now()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun setProfile(name: String, level: String) = viewModelScope.launch { settings.setProfile(name, level) }
    fun setGoal(minutes: Int) = viewModelScope.launch { settings.setDailyGoal(minutes) }
    fun setTheme(mode: ThemeMode) = viewModelScope.launch { settings.setTheme(mode) }

    fun setLanguage(tag: String) = viewModelScope.launch {
        settings.setLanguage(tag)
        Languages.apply(tag)
    }

    fun setFocusEnabled(on: Boolean) = viewModelScope.launch {
        settings.updateFocus { it.copy(enabled = on) }
        controller.sync()
    }

    fun setBreakEvery(minutes: Int) = viewModelScope.launch { settings.updateFocus { it.copy(breakEveryMinutes = minutes, breakEnabled = true) } }

    fun setReminders(on: Boolean) = viewModelScope.launch {
        val hour = user.value.reminderHour
        settings.setReminders(on, hour)
        if (on) ReminderScheduler.schedule(context, hour) else ReminderScheduler.cancel(context)
    }

    suspend fun verifyPin(pin: String) = pins.verify(pin)
    fun setPin(pin: String) = viewModelScope.launch { pins.set(pin) }
    fun clearPin() = viewModelScope.launch { pins.clear() }

    // ---------------------------------------------------------------- account & cloud backup
    val cloudConfigured: Boolean = SupabaseConfig.isConfigured
    val account: StateFlow<Account> = auth.account
    val backupPrefs: StateFlow<BackupPrefs> = backups.prefs
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    /** A friendly sentence for a failed cloud call. */
    fun cloudMessage(e: Throwable, email: String = ""): String = when ((e as? CloudException)?.code) {
        "wrong" -> context.getString(R.string.acct_wrong)
        "exists" -> context.getString(R.string.acct_exists)
        "bad_input" -> context.getString(R.string.acct_bad_input)
        "confirm_email" -> context.getString(R.string.acct_check_email, email.trim())
        "not_configured" -> context.getString(R.string.error_not_configured)
        else -> context.getString(R.string.backup_failed)
    }

    /** Runs a cloud action with the busy flag set; failures become a toast. */
    private fun cloud(action: suspend () -> Unit) = viewModelScope.launch {
        if (_busy.value) return@launch
        _busy.value = true
        try { action() } catch (e: Exception) { toast(cloudMessage(e)) } finally { _busy.value = false }
    }

    /**
     * Signs in (or creates an account). [onResult] gets null when done, or a message to show in the
     * dialog (wrong password, "check your email", ...).
     */
    fun signIn(email: String, password: String, create: Boolean, onResult: (String?) -> Unit) = viewModelScope.launch {
        _busy.value = true
        try {
            if (create && auth.signUp(email, password)) { onResult(context.getString(R.string.acct_check_email, email.trim())); return@launch }
            if (!create) auth.signIn(email, password)
            onResult(null)
            BackupScheduler.sync(context, backups.prefs.value.autoBackup)
            // First sign-in on this phone: back up right away if the account has no backup yet.
            runCatching { if (backups.fetch() == null) backups.backupNow() }
        } catch (e: Exception) {
            onResult(cloudMessage(e, email))
        } finally {
            _busy.value = false
        }
    }

    fun signOut() = viewModelScope.launch {
        claude.forgetLocal(); parents.forgetLocal(); auth.signOut(); BackupScheduler.sync(context, false)
    }

    // ---------------------------------------------------------------- AI test mode
    val testMode: StateFlow<TestMode> = testStore.state
    private val _testTrying = MutableStateFlow(false)
    val testTrying: StateFlow<Boolean> = _testTrying.asStateFlow()

    fun setTestKey(key: String) { if (key.isNotBlank()) testStore.setKey(key) }
    fun clearTestKey() = testStore.clearKey()
    fun setTestModel(model: String) = testStore.setModel(model)

    /** Asks the chosen model for a one-line hello; [onResult] gets the answer (or what went wrong). */
    fun tryTestModel(onResult: (String) -> Unit) = viewModelScope.launch {
        _testTrying.value = true
        val model = testStore.state.value.model
        val text = runCatching { directAi.tryModel(model) }.fold(
            { (reply, ms) -> context.getString(R.string.test_ok, TestModeStore.label(model), String.format(java.util.Locale.US, "%.1f", ms / 1000.0), reply) },
            { AiErrors.message(context, it) },
        )
        _testTrying.value = false
        onResult(text)
    }

    // ---------------------------------------------------------------- Parent pairing
    private val _parentCount = MutableStateFlow(if (parents.paired.value) 1 else 0)
    /** Parents paired with this account (last known). */
    val parentCount: StateFlow<Int> = _parentCount.asStateFlow()

    /** Quietly asks the server how many parents are paired (keeps the last answer when offline). */
    fun refreshParents() = viewModelScope.launch {
        if (parents.available) runCatching { parents.refresh() }.onSuccess { _parentCount.value = it }
    }

    fun parentPaired() {
        _parentCount.value += 1
        toast(context.getString(R.string.pair_done))
    }

    // ---------------------------------------------------------------- Claude (custom connector)
    val claudeLink: StateFlow<String?> = claude.link

    /** Makes the private link; [onLink] shows it with the steps for Claude. */
    fun connectClaude(onLink: (String) -> Unit) = cloud { onLink(claude.connect()) }
    fun disconnectClaude() = cloud { claude.disconnect(); toast(context.getString(R.string.claude_disconnected)) }
    fun setAutoBackup(on: Boolean) = backups.setAutoBackup(on)
    fun backupNow() = cloud { backups.backupNow(); toast(context.getString(R.string.backup_done)) }
    fun deleteBackup() = cloud { backups.delete(); toast(context.getString(R.string.backup_delete) + " ✓") }

    /** Fetches the backup; [onFound] asks the learner before anything is replaced. */
    fun findBackup(onFound: (CloudBackup) -> Unit) = cloud {
        val b = backups.fetch()
        if (b == null) toast(context.getString(R.string.backup_none)) else onFound(b)
    }

    fun restore(b: CloudBackup) = cloud { backups.restore(b.data); toast(context.getString(R.string.backup_restored)) }

    /** "Delete all my data": wipes Room + preferences, stops Focus Guard and restarts onboarding. */
    fun deleteAllData() = viewModelScope.launch {
        claude.forgetLocal()
        parents.forgetLocal()
        auth.forgetLocal()       // signs this phone out; a cloud backup stays until deleted
        backups.forgetLocal()
        controller.stop()
        ReminderScheduler.cancel(context)
        withContext(Dispatchers.IO) { db.clearAllTables() }
        settings.clearAll()
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
    }
}
