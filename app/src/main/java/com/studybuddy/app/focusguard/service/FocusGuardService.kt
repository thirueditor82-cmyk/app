package com.studybuddy.app.focusguard.service

import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.studybuddy.app.MainActivity
import com.studybuddy.app.R
import com.studybuddy.app.core.data.db.AppLimitDao
import com.studybuddy.app.core.data.prefs.FocusSettings
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.core.notifications.Notifications
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.focusguard.FocusDecision
import com.studybuddy.app.focusguard.FocusInputs
import com.studybuddy.app.focusguard.FocusPermissions
import com.studybuddy.app.focusguard.FocusRules
import com.studybuddy.app.focusguard.LockReason
import com.studybuddy.app.focusguard.overlay.LockState
import com.studybuddy.app.focusguard.overlay.OverlayController
import com.studybuddy.app.focusguard.pin.PinRepository
import com.studybuddy.app.focusguard.usage.InstalledApps
import com.studybuddy.app.focusguard.usage.ScreenState
import com.studybuddy.app.focusguard.usage.UsageMath
import com.studybuddy.app.focusguard.usage.UsageTracker
import com.studybuddy.app.parent.ParentLink
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import javax.inject.Inject

/**
 * Focus Guard monitor (foreground service). Every few seconds it checks which app is in front,
 * compares today's usage with the user's limits, schedule and break settings, and shows or hides
 * the lock overlay. Usage data never leaves the phone.
 */
@AndroidEntryPoint
class FocusGuardService : LifecycleService() {

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var usage: UsageTracker
    @Inject lateinit var limitDao: AppLimitDao
    @Inject lateinit var pins: PinRepository
    @Inject lateinit var apps: InstalledApps
    @Inject lateinit var parents: ParentLink

    private lateinit var overlay: OverlayController
    private var loop: Job? = null

    // Monitoring state (in memory; resets if the service restarts).
    private var screen = ScreenState()
    private val foreground: String? get() = screen.front
    /** The app the lock screen is covering right now (used by the parent PIN). */
    private var lockedFor: String? = null
    private var lastQuery = 0L
    private var usageToday: Map<String, Long> = emptyMap()
    private var usageAt = 0L
    private var continuousStart: Long? = null
    private var screenOffSince: Long? = null
    private var breakEndsAt: Long? = null
    private val unlockedUntil = mutableMapOf<String, Long>()
    private var lastNotificationText = ""

    companion object {
        private const val TAG = "FocusGuard"
        private const val TICK_MS = 3_000L
        private const val USAGE_REFRESH_MS = 20_000L
        private const val SCREEN_OFF_RESET_MS = 2 * 60_000L
        private const val PIN_UNLOCK_MS = 15 * 60_000L
        /** After a (re)start, look back this far so an app opened long ago is still noticed. */
        private const val FIRST_LOOK_BACK_MS = 24 * 60 * 60_000L
        /** Each check re-reads a little of the last window: Android can record events a moment late. */
        private const val QUERY_OVERLAP_MS = 15_000L
    }

    override fun onCreate() {
        super.onCreate()
        overlay = OverlayController(
            context = this,
            onOpenStudyBuddy = {
                overlay.hide()
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            },
            onGoHome = {
                overlay.hide()
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
            onPin = { pin -> parentUnlock(pin) },
        )
        startInForeground(getString(R.string.focus_notification_text))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        startInForeground(lastNotificationText.ifEmpty { getString(R.string.focus_notification_text) })
        if (loop?.isActive != true) {
            loop = lifecycleScope.launch {
                while (isActive) {
                    runCatching { tick() }.onFailure { Log.e(TAG, "Focus Guard check failed", it) }
                    delay(TICK_MS)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        overlay.hide()
        super.onDestroy()
    }

    private fun startInForeground(text: String) {
        val notification = NotificationCompat.Builder(this, Notifications.CHANNEL_FOCUS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF2F6B57.toInt())
            .setContentTitle(getString(R.string.focus_notification_title))
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(Notifications.openAppIntent(this))
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(Notifications.ID_FOCUS_SERVICE, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(Notifications.ID_FOCUS_SERVICE, notification)
        }
    }

    private suspend fun tick() {
        val focus = settings.focusNow()
        if (!focus.enabled || !FocusPermissions.allGranted(this)) {
            overlay.hide()
            stopSelf()
            return
        }
        val now = System.currentTimeMillis()

        // Screen off for a while = the learner took a break on their own.
        val power = getSystemService(PowerManager::class.java)
        if (!power.isInteractive) {
            if (screenOffSince == null) screenOffSince = now
            return
        }
        screenOffSince?.let { if (now - it >= SCREEN_OFF_RESET_MS) continuousStart = null }
        screenOffSince = null
        if (continuousStart == null) continuousStart = now

        // Which app is in front, and is another still visible (e.g. a video in picture-in-picture)?
        // Replaying the overlap again is harmless: the state ends on the newest events either way.
        val since = if (lastQuery == 0L) now - FIRST_LOOK_BACK_MS else lastQuery - QUERY_OVERLAP_MS
        val events = withContext(Dispatchers.IO) { usage.events(since, now) }
        screen = UsageMath.screen(events, if (lastQuery == 0L) ScreenState() else screen)
        lastQuery = now

        // Today's usage (refreshed every ~20 s; the current app's time is added in between).
        if (now - usageAt > USAGE_REFRESH_MS || usageAt == 0L || Dates.toLocalDate(usageAt) != Dates.today()) {
            usageToday = withContext(Dispatchers.IO) { usage.usageToday() }
            usageAt = now
        }
        val fg = foreground
        val used = if (fg != null) usageToday + (fg to (usageToday[fg] ?: 0L) + (now - usageAt)) else usageToday

        // Finished break → start counting again.
        breakEndsAt?.let { if (it <= now) { breakEndsAt = null; continuousStart = now } }

        val limits = limitDao.limitsOnce().associate { it.packageName to it.limitMinutes }
        val inputs = FocusInputs(
            nowMillis = now,
            minuteOfDay = LocalTime.now().let { it.hour * 60 + it.minute },
            foregroundPkg = fg,
            usedTodayMs = used,
            totalUsedTodayMs = usage.screenTimeMs(used),
            limitsMinutes = limits,
            totalLimitMinutes = focus.totalLimitMinutes,
            studyTimeEnabled = focus.studyTimeEnabled,
            studyStartMinute = focus.studyStartMinute,
            studyEndMinute = focus.studyEndMinute,
            breakEnabled = focus.breakEnabled,
            breakEveryMinutes = focus.breakEveryMinutes,
            breakLengthMinutes = focus.breakLengthMinutes,
            continuousUseMs = now - (continuousStart ?: now),
            breakEndsAtMillis = breakEndsAt,
            unlockedUntil = unlockedUntil,
            exemptPkgs = usage.exemptPackages,
        )
        var decision = FocusRules.evaluate(inputs)
        var lockedPkg = fg
        // A limited app can keep playing while it isn't in front (picture-in-picture, split screen):
        // cover the screen for it too. Only its own limit and study time apply here.
        if (decision == FocusDecision.None) {
            for (pkg in screen.stillVisible) {
                if (pkg !in limits) continue
                val d = FocusRules.evaluate(
                    inputs.copy(foregroundPkg = pkg, breakEnabled = false, breakEndsAtMillis = null, totalLimitMinutes = 0),
                )
                if (d is FocusDecision.Lock) { decision = d; lockedPkg = pkg; break }
            }
        }
        // Local debug log only (never uploaded): helps diagnose Focus Guard on a test device.
        if (com.studybuddy.app.BuildConfig.DEBUG) {
            Log.d(TAG, "fg=$fg visible=${screen.stillVisible} used=${(used[lockedPkg ?: ""] ?: 0L) / 1000}s limits=$limits decision=$decision")
        }
        when (decision) {
            FocusDecision.None -> if (overlay.isShowing) overlay.hide()
            FocusDecision.StartBreak -> {
                val end = now + focus.breakLengthMinutes * 60_000L
                breakEndsAt = end
                continuousStart = now
                show(LockReason.Break(end, focus.breakLengthMinutes), fg, focus)
            }
            is FocusDecision.Lock -> show(decision.reason, lockedPkg, focus)
        }
        updateNotification(focus, used, limits)
    }

    private suspend fun show(reason: LockReason, pkg: String?, focus: FocusSettings) {
        lockedFor = pkg
        val label = pkg?.let { apps.label(it) } ?: ""
        // Paired parents get one "limit reached" alert per app per day (nothing else is sent).
        if (reason is LockReason.AppLimit) parents.limitReached(label.ifBlank { reason.pkg }, reason.limitMinutes)
        overlay.show(LockState(reason, label, focus.breakEveryMinutes, pins.hasPinNow()))
    }

    /** Parent PIN: ends a break, or unlocks the current app (or all apps) for 15 minutes. */
    private suspend fun parentUnlock(pin: String): Boolean {
        if (!pins.verify(pin)) return false
        val now = System.currentTimeMillis()
        when (val r = overlay.current?.reason) {
            is LockReason.Break -> { breakEndsAt = null; continuousStart = now }
            is LockReason.TotalLimit -> unlockedUntil[FocusRules.ALL_APPS] = now + PIN_UNLOCK_MS
            is LockReason.AppLimit -> unlockedUntil[r.pkg] = now + PIN_UNLOCK_MS
            is LockReason.StudyTime, null -> (lockedFor ?: foreground)?.let { unlockedUntil[it] = now + PIN_UNLOCK_MS }
        }
        overlay.hide()
        return true
    }

    private fun updateNotification(focus: FocusSettings, used: Map<String, Long>, limits: Map<String, Int>) {
        val text = when {
            breakEndsAt != null -> getString(R.string.focus_notification_break)
            focus.totalLimitMinutes > 0 -> {
                val left = focus.totalLimitMinutes - (usage.screenTimeMs(used) / 60_000L).toInt()
                getString(R.string.focus_notification_left, Dates.minutesLabel(left.coerceAtLeast(0)))
            }
            else -> getString(R.string.focus_notification_apps, limits.size)
        }
        if (text != lastNotificationText) {
            lastNotificationText = text
            if (Notifications.canPost(this)) startInForeground(text)
        }
    }
}
