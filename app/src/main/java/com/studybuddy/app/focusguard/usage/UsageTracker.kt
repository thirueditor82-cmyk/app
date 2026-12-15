package com.studybuddy.app.focusguard.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.focusguard.FocusPermissions
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads per-app screen time with UsageStatsManager. All data stays on the device.
 */
@Singleton
class UsageTracker @Inject constructor(@ApplicationContext private val context: Context) {

    private val usm = context.getSystemService(UsageStatsManager::class.java)

    /** Launchers, System UI and Study Buddy itself never count as "distracting" or get locked. */
    val exemptPackages: Set<String> by lazy {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launchers = context.packageManager
            .queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }
        (launchers + listOf(context.packageName, "com.android.systemui", "com.android.settings")).toSet()
    }

    fun hasAccess() = FocusPermissions.hasUsageAccess(context)

    /**
     * Android 10+ reports when an activity stops being visible, so a video in picture-in-picture
     * (paused but still on screen) can be counted and locked. Older versions can't tell.
     */
    val tracksVisible: Boolean = Build.VERSION.SDK_INT >= 29

    /** Raw events between two times, converted to [UsageEv]. */
    @Suppress("DEPRECATION")
    fun events(start: Long, end: Long): List<UsageEv> {
        if (!hasAccess() || end <= start) return emptyList()
        val out = ArrayList<UsageEv>()
        val events = usm.queryEvents(start, end) ?: return out
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val type = when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> UsageEv.Type.RESUMED  // == ACTIVITY_RESUMED
                UsageEvents.Event.MOVE_TO_BACKGROUND -> UsageEv.Type.PAUSED   // == ACTIVITY_PAUSED
                ACTIVITY_STOPPED -> if (tracksVisible) UsageEv.Type.STOPPED else null
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageEv.Type.SCREEN_OFF
                else -> null
            } ?: continue
            out += UsageEv(e.packageName ?: "", type, e.timeStamp)
        }
        return out
    }

    private companion object {
        /** UsageEvents.Event.ACTIVITY_STOPPED (API 29); the literal keeps it readable on minSdk 26. */
        const val ACTIVITY_STOPPED = 23
    }

    /** Milliseconds in the foreground per package between [start] and [end]. */
    fun usageBetween(start: Long, end: Long): Map<String, Long> =
        UsageMath.fold(events(start, end), end, trackVisible = tracksVisible)

    fun usageToday(): Map<String, Long> =
        usageBetween(Dates.startOfDayMillis(LocalDate.now()), System.currentTimeMillis())

    fun usageForDay(date: LocalDate): Map<String, Long> {
        val start = Dates.startOfDayMillis(date)
        val end = minOf(Dates.startOfDayMillis(date.plusDays(1)), System.currentTimeMillis())
        return usageBetween(start, end)
    }

    /** Total screen time, ignoring launchers/System UI. */
    fun screenTimeMs(usage: Map<String, Long>): Long =
        usage.filterKeys { it !in exemptPackages || it == context.packageName }.values.sum()
}
