package com.studybuddy.app.focusguard.usage

/** A simplified usage event (pure data so the maths can be unit-tested). */
data class UsageEv(val pkg: String, val type: Type, val time: Long) {
    /**
     * RESUMED/PAUSED: an activity came to the front / lost the front.
     * STOPPED: an activity is no longer visible at all (Android 10+). Between PAUSED and STOPPED an
     * app is still on screen, e.g. a video in picture-in-picture or the other half of split screen.
     */
    enum class Type { RESUMED, PAUSED, STOPPED, SCREEN_OFF }
}

/** What is on screen after a run of events. */
data class ScreenState(
    /** The app in front (the one the learner is touching), or null. */
    val front: String? = null,
    /** Apps that lost the front but are still visible (picture-in-picture, split screen). */
    val stillVisible: Set<String> = emptySet(),
)

/** Folds foreground/background events into time on screen per app. */
object UsageMath {
    /**
     * @param events       events in time order
     * @param end          the end of the window; an app still on screen is counted up to here
     * @param trackVisible count paused-but-visible apps (picture-in-picture) too; only reliable when
     *                     the events include STOPPED (Android 10+), otherwise they never end
     * @return milliseconds on screen per package
     */
    fun fold(events: List<UsageEv>, end: Long, trackVisible: Boolean = false): Map<String, Long> {
        val totals = HashMap<String, Long>()
        var current: String? = null
        var since = 0L
        val visibleSince = HashMap<String, Long>() // paused-but-visible apps -> when they were paused
        fun add(pkg: String, from: Long, to: Long) {
            if (to > from) totals[pkg] = (totals[pkg] ?: 0L) + (to - from)
        }
        fun closeFront(at: Long) {
            val pkg = current ?: return
            add(pkg, since, at)
            current = null
        }
        fun closeVisible(pkg: String, at: Long) {
            visibleSince.remove(pkg)?.let { add(pkg, it, at) }
        }
        for (e in events) {
            when (e.type) {
                UsageEv.Type.RESUMED -> {
                    closeVisible(e.pkg, e.time)
                    if (current != e.pkg) { closeFront(e.time); current = e.pkg; since = e.time }
                }
                UsageEv.Type.PAUSED -> if (current == e.pkg) {
                    closeFront(e.time)
                    if (trackVisible) visibleSince[e.pkg] = e.time
                }
                UsageEv.Type.STOPPED -> closeVisible(e.pkg, e.time)
                UsageEv.Type.SCREEN_OFF -> {
                    closeFront(e.time)
                    visibleSince.keys.toList().forEach { closeVisible(it, e.time) }
                }
            }
        }
        closeFront(end)
        visibleSince.keys.toList().forEach { closeVisible(it, end) }
        return totals
    }

    /** What is on screen after these events, starting from [previous]. */
    fun screen(events: List<UsageEv>, previous: ScreenState): ScreenState {
        var front = previous.front
        val visible = previous.stillVisible.toMutableSet()
        for (e in events) {
            when (e.type) {
                UsageEv.Type.RESUMED -> { front = e.pkg; visible -= e.pkg }
                UsageEv.Type.PAUSED -> if (front == e.pkg) { front = null; visible += e.pkg }
                UsageEv.Type.STOPPED -> visible -= e.pkg
                UsageEv.Type.SCREEN_OFF -> { front = null; visible.clear() }
            }
        }
        return ScreenState(front, visible)
    }

    /** The app in the foreground after these events, or null. */
    fun lastForeground(events: List<UsageEv>, previous: String?): String? =
        screen(events, ScreenState(previous)).front
}
