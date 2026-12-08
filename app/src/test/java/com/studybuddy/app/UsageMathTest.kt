package com.studybuddy.app

import com.studybuddy.app.focusguard.usage.UsageEv
import com.studybuddy.app.focusguard.usage.UsageEv.Type.PAUSED
import com.studybuddy.app.focusguard.usage.UsageEv.Type.RESUMED
import com.studybuddy.app.focusguard.usage.UsageEv.Type.SCREEN_OFF
import com.studybuddy.app.focusguard.usage.UsageMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageMathTest {
    @Test fun foldsForegroundTime() {
        val events = listOf(
            UsageEv("a", RESUMED, 0), UsageEv("a", PAUSED, 100),
            UsageEv("b", RESUMED, 100), UsageEv("b", PAUSED, 250),
            UsageEv("a", RESUMED, 300),
        )
        val totals = UsageMath.fold(events, end = 400)
        assertEquals(200L, totals["a"])
        assertEquals(150L, totals["b"])
    }

    @Test fun screenOffClosesSession() {
        val totals = UsageMath.fold(listOf(UsageEv("a", RESUMED, 0), UsageEv("", SCREEN_OFF, 50)), end = 1000)
        assertEquals(50L, totals["a"])
    }

    @Test fun lastForeground() {
        assertEquals("b", UsageMath.lastForeground(listOf(UsageEv("a", RESUMED, 0), UsageEv("b", RESUMED, 5)), null))
        assertNull(UsageMath.lastForeground(listOf(UsageEv("a", PAUSED, 9)), "a"))
        assertEquals("a", UsageMath.lastForeground(emptyList(), "a"))
    }
}
