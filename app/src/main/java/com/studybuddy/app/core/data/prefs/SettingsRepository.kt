package com.studybuddy.app.core.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.studybuddy.app.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Learner profile + app preferences. */
data class UserSettings(
    val onboardingDone: Boolean = false,
    val name: String = "",
    val level: String = "",
    val languageTag: String = "en",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dailyGoalMinutes: Int = 60,
    val remindersEnabled: Boolean = false,
    val reminderHour: Int = 18,
)

/** Focus Guard configuration. Times of day are minutes after midnight. */
data class FocusSettings(
    val enabled: Boolean = false,
    val breakEnabled: Boolean = true,
    val breakEveryMinutes: Int = 45,
    val breakLengthMinutes: Int = 10,
    val totalLimitMinutes: Int = 0, // 0 = off
    val studyTimeEnabled: Boolean = false,
    val studyStartMinute: Int = 17 * 60,
    val studyEndMinute: Int = 19 * 60,
    val pomodoroStudyMinutes: Int = 25,
    val pomodoroBreakMinutes: Int = 5,
)

/** Salted hash of the parent PIN (never the PIN itself). */
data class PinRecord(val hash: String, val salt: String)

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private object K {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val name = stringPreferencesKey("name")
        val level = stringPreferencesKey("level")
        val language = stringPreferencesKey("language")
        val theme = stringPreferencesKey("theme")
        val goal = intPreferencesKey("daily_goal")
        val reminders = booleanPreferencesKey("reminders")
        val reminderHour = intPreferencesKey("reminder_hour")

        val fgEnabled = booleanPreferencesKey("fg_enabled")
        val breakEnabled = booleanPreferencesKey("fg_break_enabled")
        val breakEvery = intPreferencesKey("fg_break_every")
        val breakLength = intPreferencesKey("fg_break_length")
        val totalLimit = intPreferencesKey("fg_total_limit")
        val studyTime = booleanPreferencesKey("fg_study_time")
        val studyStart = intPreferencesKey("fg_study_start")
        val studyEnd = intPreferencesKey("fg_study_end")
        val pomoStudy = intPreferencesKey("pomo_study")
        val pomoBreak = intPreferencesKey("pomo_break")

        val pinHash = stringPreferencesKey("pin_hash")
        val pinSalt = stringPreferencesKey("pin_salt")
    }

    private val store get() = context.dataStore

    val user: Flow<UserSettings> = store.data.map { p ->
        UserSettings(
            onboardingDone = p[K.onboardingDone] ?: false,
            name = p[K.name] ?: "",
            level = p[K.level] ?: "",
            languageTag = p[K.language] ?: "en",
            themeMode = runCatching { ThemeMode.valueOf(p[K.theme] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            dailyGoalMinutes = p[K.goal] ?: 60,
            remindersEnabled = p[K.reminders] ?: false,
            reminderHour = p[K.reminderHour] ?: 18,
        )
    }

    val focus: Flow<FocusSettings> = store.data.map { p ->
        val d = FocusSettings()
        FocusSettings(
            enabled = p[K.fgEnabled] ?: d.enabled,
            breakEnabled = p[K.breakEnabled] ?: d.breakEnabled,
            breakEveryMinutes = p[K.breakEvery] ?: d.breakEveryMinutes,
            breakLengthMinutes = p[K.breakLength] ?: d.breakLengthMinutes,
            totalLimitMinutes = p[K.totalLimit] ?: d.totalLimitMinutes,
            studyTimeEnabled = p[K.studyTime] ?: d.studyTimeEnabled,
            studyStartMinute = p[K.studyStart] ?: d.studyStartMinute,
            studyEndMinute = p[K.studyEnd] ?: d.studyEndMinute,
            pomodoroStudyMinutes = p[K.pomoStudy] ?: d.pomodoroStudyMinutes,
            pomodoroBreakMinutes = p[K.pomoBreak] ?: d.pomodoroBreakMinutes,
        )
    }

    val pin: Flow<PinRecord?> = store.data.map { p ->
        val h = p[K.pinHash]; val s = p[K.pinSalt]
        if (h.isNullOrEmpty() || s.isNullOrEmpty()) null else PinRecord(h, s)
    }

    suspend fun userNow() = user.first()
    suspend fun focusNow() = focus.first()

    suspend fun completeOnboarding() = store.edit { it[K.onboardingDone] = true }
    suspend fun setProfile(name: String, level: String) = store.edit { it[K.name] = name.trim(); it[K.level] = level }
    suspend fun setLanguage(tag: String) = store.edit { it[K.language] = tag }
    suspend fun setTheme(mode: ThemeMode) = store.edit { it[K.theme] = mode.name }
    suspend fun setDailyGoal(minutes: Int) = store.edit { it[K.goal] = minutes }
    suspend fun setReminders(enabled: Boolean, hour: Int? = null) = store.edit {
        it[K.reminders] = enabled
        if (hour != null) it[K.reminderHour] = hour
    }

    suspend fun updateFocus(transform: (FocusSettings) -> FocusSettings) = store.edit { p ->
        val current = FocusSettings(
            enabled = p[K.fgEnabled] ?: false,
            breakEnabled = p[K.breakEnabled] ?: true,
            breakEveryMinutes = p[K.breakEvery] ?: 45,
            breakLengthMinutes = p[K.breakLength] ?: 10,
            totalLimitMinutes = p[K.totalLimit] ?: 0,
            studyTimeEnabled = p[K.studyTime] ?: false,
            studyStartMinute = p[K.studyStart] ?: 17 * 60,
            studyEndMinute = p[K.studyEnd] ?: 19 * 60,
            pomodoroStudyMinutes = p[K.pomoStudy] ?: 25,
            pomodoroBreakMinutes = p[K.pomoBreak] ?: 5,
        )
        val n = transform(current)
        p[K.fgEnabled] = n.enabled
        p[K.breakEnabled] = n.breakEnabled
        p[K.breakEvery] = n.breakEveryMinutes
        p[K.breakLength] = n.breakLengthMinutes
        p[K.totalLimit] = n.totalLimitMinutes
        p[K.studyTime] = n.studyTimeEnabled
        p[K.studyStart] = n.studyStartMinute
        p[K.studyEnd] = n.studyEndMinute
        p[K.pomoStudy] = n.pomodoroStudyMinutes
        p[K.pomoBreak] = n.pomodoroBreakMinutes
    }

    suspend fun setPin(record: PinRecord?) = store.edit {
        if (record == null) { it.remove(K.pinHash); it.remove(K.pinSalt) }
        else { it[K.pinHash] = record.hash; it[K.pinSalt] = record.salt }
    }

    /** Wipes profile and preferences (used by "Delete all my data"). */
    suspend fun clearAll() = store.edit { it.clear() }
}
