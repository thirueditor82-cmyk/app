package com.studybuddy.app

import com.studybuddy.app.focusguard.FocusDecision
import com.studybuddy.app.focusguard.FocusInputs
import com.studybuddy.app.focusguard.FocusRules
import com.studybuddy.app.focusguard.LockReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusRulesTest {
    private val min = 60_000L
    private fun inputs(
        pkg: String? = "com.video",
        used: Long = 0,
        limit: Int? = 60,
        total: Int = 0,
        continuous: Long = 0,
        breakEnds: Long? = null,
        studyTime: Boolean = false,
        minuteOfDay: Int = 12 * 60,
        unlocked: Map<String, Long> = emptyMap(),
    ) = FocusInputs(
        nowMillis = 1_000_000L, minuteOfDay = minuteOfDay, foregroundPkg = pkg,
        usedTodayMs = if (pkg != null) mapOf(pkg to used) else emptyMap(), totalUsedTodayMs = used,
        limitsMinutes = if (limit != null && pkg != null) mapOf(pkg to limit) else emptyMap(), totalLimitMinutes = total,
        studyTimeEnabled = studyTime, studyStartMinute = 17 * 60, studyEndMinute = 19 * 60,
        breakEnabled = true, breakEveryMinutes = 45, breakLengthMinutes = 10, continuousUseMs = continuous,
        breakEndsAtMillis = breakEnds, unlockedUntil = unlocked, exemptPkgs = setOf("com.launcher", "com.studybuddy.app"),
    )

    @Test fun underLimit_noLock() = assertEquals(FocusDecision.None, FocusRules.evaluate(inputs(used = 30 * min)))

    @Test fun overLimit_locksApp() = assertEquals(
        FocusDecision.Lock(LockReason.AppLimit("com.video", 60)), FocusRules.evaluate(inputs(used = 60 * min)),
    )

    @Test fun exemptApps_neverLocked() =
        assertEquals(FocusDecision.None, FocusRules.evaluate(inputs(pkg = "com.launcher", used = 999 * min, breakEnds = 2_000_000L)))

    @Test fun longContinuousUse_startsBreak() =
        assertEquals(FocusDecision.StartBreak, FocusRules.evaluate(inputs(continuous = 45 * min)))

    @Test fun activeBreak_locksEveryNonExemptApp() {
        val d = FocusRules.evaluate(inputs(pkg = "com.any", limit = null, breakEnds = 1_500_000L))
        assertTrue(d is FocusDecision.Lock && d.reason is LockReason.Break)
    }

    @Test fun studyTime_locksDistractingApps() = assertEquals(
        FocusDecision.Lock(LockReason.StudyTime(19 * 60)), FocusRules.evaluate(inputs(studyTime = true, minuteOfDay = 18 * 60)),
    )

    @Test fun totalLimit_locksWhenReached() = assertEquals(
        FocusDecision.Lock(LockReason.TotalLimit(120)), FocusRules.evaluate(inputs(limit = null, total = 120, used = 121 * min)),
    )

    @Test fun pinUnlock_allowsApp() =
        assertEquals(FocusDecision.None, FocusRules.evaluate(inputs(used = 90 * min, unlocked = mapOf("com.video" to 2_000_000L))))

    @Test fun studyWindow_crossingMidnight() {
        assertTrue(FocusRules.inStudyTime(23 * 60, 22 * 60, 6 * 60))
        assertTrue(FocusRules.inStudyTime(60, 22 * 60, 6 * 60))
        assertFalse(FocusRules.inStudyTime(12 * 60, 22 * 60, 6 * 60))
    }
}
