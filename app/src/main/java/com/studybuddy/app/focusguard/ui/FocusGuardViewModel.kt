package com.studybuddy.app.focusguard.ui

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.app.core.data.db.AppLimitDao
import com.studybuddy.app.core.data.db.AppLimitEntity
import com.studybuddy.app.core.data.prefs.FocusSettings
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.focusguard.FocusGuardController
import com.studybuddy.app.focusguard.FocusPermissions
import com.studybuddy.app.focusguard.pin.PinRepository
import com.studybuddy.app.focusguard.pomodoro.PomodoroState
import com.studybuddy.app.focusguard.pomodoro.PomodoroTimer
import com.studybuddy.app.focusguard.usage.InstalledApp
import com.studybuddy.app.focusguard.usage.InstalledApps
import com.studybuddy.app.focusguard.usage.UsageTracker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class AppRow(val pkg: String, val label: String, val limitMinutes: Int, val usedMinutes: Int)
data class Perms(val usage: Boolean = false, val overlay: Boolean = false, val battery: Boolean = true) { val granted: Boolean get() = usage && overlay }

@HiltViewModel
class FocusGuardViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val limitDao: AppLimitDao,
    private val usage: UsageTracker,
    private val apps: InstalledApps,
    private val controller: FocusGuardController,
    private val pins: PinRepository,
    private val pomodoro: PomodoroTimer,
) : ViewModel() {

    val focus: StateFlow<FocusSettings> = settings.focus.stateIn(viewModelScope, SharingStarted.Eagerly, FocusSettings())
    val hasPin: StateFlow<Boolean> = pins.hasPin.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val timer: StateFlow<PomodoroState> = pomodoro.state

    private val usageToday = MutableStateFlow<Map<String, Long>>(emptyMap())
    val rows: StateFlow<List<AppRow>> = combine(limitDao.limits(), usageToday) { limits, used ->
        limits.map { AppRow(it.packageName, it.label, it.limitMinutes, ((used[it.packageName] ?: 0L) / 60_000L).toInt()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _perms = MutableStateFlow(Perms())
    val perms: StateFlow<Perms> = _perms.asStateFlow()

    private val _installed = MutableStateFlow<List<InstalledApp>>(emptyList())
    val installed: StateFlow<List<InstalledApp>> = _installed.asStateFlow()

    /** True once the parent PIN was entered on this screen (or when no PIN is set). */
    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    fun refresh() = viewModelScope.launch {
        _perms.value = Perms(
            FocusPermissions.hasUsageAccess(context),
            FocusPermissions.canDrawOverlays(context),
            FocusPermissions.ignoresBatteryOptimizations(context),
        )
        usageToday.value = withContext(Dispatchers.IO) { usage.usageToday() }
        controller.sync()
    }

    fun loadInstalled() = viewModelScope.launch { if (_installed.value.isEmpty()) _installed.value = apps.launchableApps() }

    suspend fun icon(pkg: String): ImageBitmap? = apps.icon(pkg)

    suspend fun verifyPin(pin: String): Boolean = pins.verify(pin).also { if (it) _unlocked.value = true }

    fun setEnabled(on: Boolean) = viewModelScope.launch {
        settings.updateFocus { it.copy(enabled = on) }
        controller.sync()
    }

    fun setLimit(pkg: String, label: String, minutes: Int) = viewModelScope.launch {
        limitDao.upsert(AppLimitEntity(pkg, label, minutes))
    }

    fun removeApp(pkg: String) = viewModelScope.launch { limitDao.delete(pkg) }

    fun update(transform: (FocusSettings) -> FocusSettings) = viewModelScope.launch {
        settings.updateFocus(transform)
        if (!timer.value.running) pomodoro.reset()
    }

    fun startTimer() = pomodoro.start()
    fun pauseTimer() = pomodoro.pause()
    fun resetTimer() { pomodoro.reset() }
    fun skipTimer() { pomodoro.skip() }
}
