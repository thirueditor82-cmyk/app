package com.studybuddy.app.focusguard.usage

/** A simplified usage event (pure data so the maths can be unit-tested). */
data class UsageEv(val pkg: String, val type: Type, val time: Long) {
    enum class Type { RESUMED, PAUSED, SCREEN_OFF }
}

/** Folds foreground/background events into time-in-foreground per app. */
object UsageMath {
    /**
     * @param events events in time order
     * @param end    the end of the window; an app still in the foreground is counted up to here
     * @return milliseconds in the foreground per package
     */
    fun fold(events: List<UsageEv>, end: Long): Map<String, Long> {
        val totals = HashMap<String, Long>()
        var current: String? = null
        var since = 0L
        fun close(at: Long) {
            val pkg = current ?: return
            if (at > since) totals[pkg] = (totals[pkg] ?: 0L) + (at - since)
            current = null
        }
        for (e in events) {
            when (e.type) {
                UsageEv.Type.RESUMED -> if (current != e.pkg) { close(e.time); current = e.pkg; since = e.time }
                UsageEv.Type.PAUSED -> if (current == e.pkg) close(e.time)
                UsageEv.Type.SCREEN_OFF -> close(e.time)
            }
        }
        close(end)
        return totals
    }

    /** The app in the foreground after these events, or null. */
    fun lastForeground(events: List<UsageEv>, previous: String?): String? {
        var current = previous
        for (e in events) {
            when (e.type) {
                UsageEv.Type.RESUMED -> current = e.pkg
                UsageEv.Type.PAUSED -> if (current == e.pkg) current = null
                UsageEv.Type.SCREEN_OFF -> current = null
            }
        }
        return current
    }
}
