package com.studybuddy.app.focusguard

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.studybuddy.app.core.data.db.AppLimitDao
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.focusguard.service.FocusGuardService
import com.studybuddy.app.focusguard.service.FocusWatchdogWorker
import com.studybuddy.app.focusguard.usage.UsageTracker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Short status for the home screen pill. */
data class FocusStatus(val enabled: Boolean, val needsPermission: Boolean, val minutesLeft: Int?, val guardedApps: Int)

/** Starts/stops the monitor service and summarises the current state. */
@Singleton
class FocusGuardController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val limitDao: AppLimitDao,
    private val usage: UsageTracker,
) {
    /** Runs the service if Focus Guard is on and permitted; otherwise stops it. */
    suspend fun sync() {
        val enabled = settings.focusNow().enabled
        if (enabled) FocusWatchdogWorker.schedule(context) else FocusWatchdogWorker.cancel(context)
        if (enabled && FocusPermissions.allGranted(context)) start() else stop()
    }

    fun start() {
        // Android may refuse to start it from the background (e.g. from the watchdog); the next
        // check or opening the app starts it instead, so a refusal must not crash anything.
        runCatching { ContextCompat.startForegroundService(context, Intent(context, FocusGuardService::class.java)) }
    }

    fun stop() {
        context.stopService(Intent(context, FocusGuardService::class.java))
    }

    suspend fun status(): FocusStatus = withContext(Dispatchers.Default) {
        val focus = settings.focusNow()
        val limits = limitDao.limitsOnce()
        if (!focus.enabled) return@withContext FocusStatus(false, false, null, limits.size)
        if (!FocusPermissions.allGranted(context)) return@withContext FocusStatus(true, true, null, limits.size)
        val today = usage.usageToday()
        val left: Int? = when {
            focus.totalLimitMinutes > 0 ->
                focus.totalLimitMinutes - (usage.screenTimeMs(today) / 60_000L).toInt()
            limits.isNotEmpty() ->
                limits.sumOf { (it.limitMinutes - ((today[it.packageName] ?: 0L) / 60_000L).toInt()).coerceAtLeast(0) }
            else -> null
        }
        FocusStatus(true, false, left?.coerceAtLeast(0), limits.size)
    }

    fun minutesLabel(minutes: Int) = Dates.minutesLabel(minutes)
}
