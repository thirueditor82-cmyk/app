package com.studybuddy.app.core.study

import android.os.SystemClock
import com.studybuddy.app.core.data.db.StudyDao
import com.studybuddy.app.core.data.db.StudyDayEntity
import com.studybuddy.app.core.di.ApplicationScope
import com.studybuddy.app.core.util.Dates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Records how long Study Buddy is open each day, and computes the study streak. */
@Singleton
class StudyTimeTracker @Inject constructor(
    private val studyDao: StudyDao,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private var visibleSince: Long? = null
    private var carrySeconds = 0L

    fun onAppVisible() { visibleSince = SystemClock.elapsedRealtime() }

    fun onAppHidden() {
        val start = visibleSince ?: return
        visibleSince = null
        val seconds = (SystemClock.elapsedRealtime() - start) / 1000 + carrySeconds
        val minutes = (seconds / 60).toInt()
        carrySeconds = seconds % 60
        if (minutes > 0) scope.launch { studyDao.addMinutes(Dates.todayKey(), minutes) }
    }

    /** Adds a finished Pomodoro study session. */
    fun addMinutes(minutes: Int) { scope.launch { studyDao.addMinutes(Dates.todayKey(), minutes) } }
}

/** Pure streak logic (unit-tested): consecutive days ending today (or yesterday) with ≥ [minMinutes]. */
object Streaks {
    fun current(days: List<StudyDayEntity>, today: LocalDate, minMinutes: Int = 5): Int {
        val studied = days.filter { it.minutes >= minMinutes }.map { it.date }.toSet()
        var day = if (studied.contains(today.toString())) today else today.minusDays(1)
        var streak = 0
        while (studied.contains(day.toString())) { streak++; day = day.minusDays(1) }
        return streak
    }
}
