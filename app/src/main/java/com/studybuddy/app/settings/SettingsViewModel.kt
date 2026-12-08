package com.studybuddy.app.settings

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.app.MainActivity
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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

    /** "Delete all my data": wipes Room + preferences, stops Focus Guard and restarts onboarding. */
    fun deleteAllData() = viewModelScope.launch {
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
