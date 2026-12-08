package com.studybuddy.app.tools.planner

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.app.R
import com.studybuddy.app.core.data.db.ExamEntity
import com.studybuddy.app.core.data.db.PlanItemEntity
import com.studybuddy.app.core.data.db.PlannerDao
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.core.work.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class PlannerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: PlannerDao,
    private val settings: SettingsRepository,
    private val handle: SavedStateHandle,
) : ViewModel() {

    val exams: StateFlow<List<ExamEntity>> = dao.exams()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Plan items grouped by date (today onwards). */
    val plan: StateFlow<Map<String, List<PlanItemEntity>>> = dao.planItems()
        .map { items -> items.filter { it.date >= LocalDate.now().toString() }.groupBy { it.date } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val reminders: StateFlow<Pair<Boolean, Int>> = settings.user.map { it.remindersEnabled to it.reminderHour }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false to 18)

    val dailyMinutes: StateFlow<Int> = handle.getStateFlow("dailyMinutes", 120)
    fun setDailyMinutes(m: Int) { handle["dailyMinutes"] = m }

    fun addExam(subject: String, date: LocalDate) = viewModelScope.launch {
        if (subject.isNotBlank()) dao.insertExam(ExamEntity(subject = subject.trim(), date = date.toString()))
    }

    fun deleteExam(id: Long) = viewModelScope.launch { dao.deleteExam(id) }

    fun generate() = viewModelScope.launch {
        val list = dao.exams().first().map { PlanGenerator.Exam(it.subject, LocalDate.parse(it.date)) }
        val items = PlanGenerator.generate(list, LocalDate.now(), dailyMinutes.value) { days ->
            context.getString(
                when {
                    days <= 1L -> R.string.task_final_revision
                    days <= 3L -> R.string.task_practice_test
                    days <= 7L -> R.string.task_practice_questions
                    else -> R.string.task_learn_new
                },
            )
        }
        dao.replacePlan(items)
    }

    fun toggleDone(item: PlanItemEntity) = viewModelScope.launch { dao.setDone(item.id, !item.done) }

    fun setReminders(enabled: Boolean, hour: Int) = viewModelScope.launch {
        settings.setReminders(enabled, hour)
        if (enabled) ReminderScheduler.schedule(context, hour) else ReminderScheduler.cancel(context)
    }
}
