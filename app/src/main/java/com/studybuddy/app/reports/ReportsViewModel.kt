package com.studybuddy.app.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.app.core.data.db.AppLimitDao
import com.studybuddy.app.core.data.db.StudyDao
import com.studybuddy.app.core.study.Streaks
import com.studybuddy.app.core.util.Dates
import com.studybuddy.app.focusguard.usage.UsageTracker
import com.studybuddy.app.ui.components.BarDay
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

data class AppTotal(val label: String, val minutes: Int)

data class ReportState(
    val loading: Boolean = true,
    val days: List<BarDay> = emptyList(),
    val totalStudyMinutes: Int = 0,
    val totalScreenMinutes: Int = 0,
    val bestDay: String? = null,
    val streak: Int = 0,
    val apps: List<AppTotal> = emptyList(),
    val hasUsageAccess: Boolean = true,
)

/** Builds the last-7-days report from Room (study time) and UsageStatsManager (screen time). */
@HiltViewModel
class ReportsViewModel @Inject constructor(
    private val studyDao: StudyDao,
    private val limitDao: AppLimitDao,
    private val usage: UsageTracker,
) : ViewModel() {
    private val _state = MutableStateFlow(ReportState())
    val state: StateFlow<ReportState> = _state.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _state.value = withContext(Dispatchers.IO) { build() }
    }

    private suspend fun build(): ReportState {
        val today = LocalDate.now()
        val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
        val study = studyDao.allOnce()
        val studyByDay = study.associate { it.date to it.minutes }
        val access = usage.hasAccess()
        val limits = limitDao.limitsOnce()
        val appTotals = HashMap<String, Long>()

        val days = week.map { d ->
            val usageMap = if (access) usage.usageForDay(d) else emptyMap()
            limits.forEach { l -> appTotals[l.label] = (appTotals[l.label] ?: 0L) + (usageMap[l.packageName] ?: 0L) }
            BarDay(Dates.shortDay(d), studyByDay[d.toString()] ?: 0, (usage.screenTimeMs(usageMap) / 60_000L).toInt())
        }
        val best = week.zip(days).filter { it.second.study > 0 }.maxByOrNull { it.second.study }?.first
        return ReportState(
            loading = false,
            days = days,
            totalStudyMinutes = days.sumOf { it.study },
            totalScreenMinutes = days.sumOf { it.screen },
            bestDay = best?.let { Dates.pretty(it) },
            streak = Streaks.current(study, today),
            apps = appTotals.map { AppTotal(it.key, (it.value / 60_000L).toInt()) }.sortedByDescending { it.minutes },
            hasUsageAccess = access,
        )
    }
}
