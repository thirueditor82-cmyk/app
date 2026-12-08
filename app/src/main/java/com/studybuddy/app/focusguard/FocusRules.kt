package com.studybuddy.app.focusguard

/** Why an app is being covered by the lock screen. */
sealed interface LockReason {
    /** The app's own daily limit is used up. */
    data class AppLimit(val pkg: String, val limitMinutes: Int) : LockReason
    /** The optional whole-phone daily limit is used up. */
    data class TotalLimit(val limitMinutes: Int) : LockReason
    /** Scheduled study time; ends at [endMinuteOfDay]. */
    data class StudyTime(val endMinuteOfDay: Int) : LockReason
    /** A healthy break after long continuous use; ends at [endsAtMillis]. */
    data class Break(val endsAtMillis: Long, val lengthMinutes: Int) : LockReason
}

sealed interface FocusDecision {
    data object None : FocusDecision
    data object StartBreak : FocusDecision
    data class Lock(val reason: LockReason) : FocusDecision
}

/** Everything the rules need, captured at one moment. */
data class FocusInputs(
    val nowMillis: Long,
    val minuteOfDay: Int,
    val foregroundPkg: String?,
    val usedTodayMs: Map<String, Long>,
    val totalUsedTodayMs: Long,
    val limitsMinutes: Map<String, Int>,
    val totalLimitMinutes: Int,
    val studyTimeEnabled: Boolean,
    val studyStartMinute: Int,
    val studyEndMinute: Int,
    val breakEnabled: Boolean,
    val breakEveryMinutes: Int,
    val breakLengthMinutes: Int,
    val continuousUseMs: Long,
    val breakEndsAtMillis: Long?,
    val unlockedUntil: Map<String, Long>,
    val exemptPkgs: Set<String>,
)

/** Pure decision logic for Focus Guard (unit-tested). */
object FocusRules {
    const val ALL_APPS = "*"

    fun inStudyTime(minute: Int, start: Int, end: Int): Boolean =
        if (start == end) false
        else if (start < end) minute in start until end
        else minute >= start || minute < end // crosses midnight

    fun evaluate(i: FocusInputs): FocusDecision {
        val pkg = i.foregroundPkg ?: return FocusDecision.None
        if (pkg in i.exemptPkgs) return FocusDecision.None
        val unlocked = maxOf(i.unlockedUntil[pkg] ?: 0L, i.unlockedUntil[ALL_APPS] ?: 0L)
        if (unlocked > i.nowMillis) return FocusDecision.None

        // 1. A break in progress covers every app.
        val breakEnd = i.breakEndsAtMillis
        if (breakEnd != null && breakEnd > i.nowMillis) {
            return FocusDecision.Lock(LockReason.Break(breakEnd, i.breakLengthMinutes))
        }
        // 2. Time for a break after long continuous use.
        if (i.breakEnabled && i.breakEveryMinutes > 0 && i.continuousUseMs >= i.breakEveryMinutes * 60_000L) {
            return FocusDecision.StartBreak
        }
        // 3. Distracting apps: study time, then their own limit.
        val limit = i.limitsMinutes[pkg]
        if (limit != null) {
            if (i.studyTimeEnabled && inStudyTime(i.minuteOfDay, i.studyStartMinute, i.studyEndMinute)) {
                return FocusDecision.Lock(LockReason.StudyTime(i.studyEndMinute))
            }
            if ((i.usedTodayMs[pkg] ?: 0L) >= limit * 60_000L) {
                return FocusDecision.Lock(LockReason.AppLimit(pkg, limit))
            }
        }
        // 4. Optional whole-phone limit.
        if (i.totalLimitMinutes > 0 && i.totalUsedTodayMs >= i.totalLimitMinutes * 60_000L) {
            return FocusDecision.Lock(LockReason.TotalLimit(i.totalLimitMinutes))
        }
        return FocusDecision.None
    }
}
