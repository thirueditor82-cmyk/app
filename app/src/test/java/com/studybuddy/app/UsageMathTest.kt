package com.studybuddy.app

import com.studybuddy.app.focusguard.usage.UsageEv
import com.studybuddy.app.focusguard.usage.UsageEv.Type.PAUSED
import com.studybuddy.app.focusguard.usage.UsageEv.Type.RESUMED
import com.studybuddy.app.focusguard.usage.UsageEv.Type.SCREEN_OFF
import com.studybuddy.app.focusguard.usage.UsageEv.Type.STOPPED
import com.studybuddy.app.focusguard.usage.ScreenState
import com.studybuddy.app.focusguard.usage.UsageMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    // YouTube goes to picture-in-picture: paused (still on screen), the launcher comes to the front.
    private val pip = listOf(
        UsageEv("yt", RESUMED, 0), UsageEv("yt", PAUSED, 100), UsageEv("home", RESUMED, 110),
    )

    @Test fun pictureInPictureStaysVisible() {
        val s = UsageMath.screen(pip, ScreenState())
        assertEquals("home", s.front)
        assertEquals(setOf("yt"), s.stillVisible)
    }

    @Test fun stoppedOrScreenOffEndsVisibility() {
        assertTrue(UsageMath.screen(pip + UsageEv("yt", STOPPED, 200), ScreenState()).stillVisible.isEmpty())
        assertTrue(UsageMath.screen(pip + UsageEv("", SCREEN_OFF, 200), ScreenState()).stillVisible.isEmpty())
        // Back to full screen: in front again, no longer "behind".
        val back = UsageMath.screen(pip + UsageEv("yt", RESUMED, 300), ScreenState())
        assertEquals("yt", back.front)
        assertTrue(back.stillVisible.isEmpty())
    }

    @Test fun ordinarySwitchLeavesNothingBehind() {
        val events = listOf(
            UsageEv("a", RESUMED, 0), UsageEv("a", PAUSED, 100), UsageEv("b", RESUMED, 120), UsageEv("a", STOPPED, 500),
        )
        val s = UsageMath.screen(events, ScreenState())
        assertEquals(ScreenState("b", emptySet()), s)
    }

    @Test fun replayingAnOverlapGivesTheSameState() {
        val events = listOf(UsageEv("a", RESUMED, 0), UsageEv("a", PAUSED, 100), UsageEv("b", RESUMED, 120))
        val once = UsageMath.screen(events, ScreenState())
        assertEquals(once, UsageMath.screen(events.drop(1), once))
        assertEquals(once, UsageMath.screen(events, once))
    }

    @Test fun pictureInPictureTimeCounts() {
        val totals = UsageMath.fold(pip + UsageEv("yt", STOPPED, 1_000), end = 2_000, trackVisible = true)
        assertEquals(1_000L, totals["yt"]) // 100 in front + 900 in picture-in-picture
        assertEquals(1_890L, totals["home"])
        // Without STOPPED events (Android 9 and older) only front time counts.
        assertEquals(100L, UsageMath.fold(pip, end = 2_000)["yt"])
    }
}
