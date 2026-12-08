package com.studybuddy.app.focusguard.pomodoro

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.studybuddy.app.R
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.core.di.ApplicationScope
import com.studybuddy.app.core.notifications.Notifications
import com.studybuddy.app.core.study.StudyTimeTracker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class PomodoroPhase { STUDY, BREAK }

data class PomodoroState(
    val phase: PomodoroPhase = PomodoroPhase.STUDY,
    val running: Boolean = false,
    val remainingMs: Long = 25 * 60_000L,
    val totalMs: Long = 25 * 60_000L,
    val sessionsDone: Int = 0,
) {
    val progress: Float get() = if (totalMs == 0L) 0f else remainingMs.toFloat() / totalMs
}

/**
 * 25/5 Pomodoro timer. Keeps an end time (robust to the UI going away); a WorkManager job
 * posts the "time's up" notification even if the app process is killed.
 */
@Singleton
class PomodoroTimer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val tracker: StudyTimeTracker,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(PomodoroState())
    val state: StateFlow<PomodoroState> = _state.asStateFlow()
    private var endsAt = 0L
    private var ticker: Job? = null

    init {
        reset()
    }

    fun start() {
        val s = _state.value
        if (s.running) return
        endsAt = System.currentTimeMillis() + s.remainingMs
        _state.value = s.copy(running = true)
        scheduleNotification(s.remainingMs, s.phase)
        ticker = scope.launch {
            while (isActive) {
                val left = endsAt - System.currentTimeMillis()
                if (left <= 0) { complete(); break }
                _state.update { it.copy(remainingMs = left) }
                delay(250)
            }
        }
    }

    fun pause() {
        ticker?.cancel()
        cancelNotification()
        _state.update { it.copy(running = false, remainingMs = (endsAt - System.currentTimeMillis()).coerceAtLeast(0)) }
    }

    fun reset() = scope.launch {
        ticker?.cancel()
        cancelNotification()
        val f = settings.focusNow()
        val total = f.pomodoroStudyMinutes * 60_000L
        _state.update { PomodoroState(PomodoroPhase.STUDY, false, total, total, it.sessionsDone) }
    }

    fun skip() = scope.launch { ticker?.cancel(); cancelNotification(); complete(notify = false) }

    private suspend fun complete(notify: Boolean = true) {
        val f = settings.focusNow()
        val s = _state.value
        if (s.phase == PomodoroPhase.STUDY && notify) tracker.addMinutes(f.pomodoroStudyMinutes)
        val nextPhase = if (s.phase == PomodoroPhase.STUDY) PomodoroPhase.BREAK else PomodoroPhase.STUDY
        val total = (if (nextPhase == PomodoroPhase.STUDY) f.pomodoroStudyMinutes else f.pomodoroBreakMinutes) * 60_000L
        _state.value = PomodoroState(
            nextPhase, false, total, total,
            s.sessionsDone + if (s.phase == PomodoroPhase.STUDY && notify) 1 else 0,
        )
        if (notify) PomodoroWorker.notifyDone(context, s.phase)
    }

    private fun scheduleNotification(delayMs: Long, phase: PomodoroPhase) {
        val request = OneTimeWorkRequestBuilder<PomodoroWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(PomodoroWorker.KEY_PHASE to phase.name))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(PomodoroWorker.WORK, ExistingWorkPolicy.REPLACE, request)
    }

    private fun cancelNotification() = WorkManager.getInstance(context).cancelUniqueWork(PomodoroWorker.WORK)
}

/** Posts the gentle "time's up" notification (the channel plays the default soft sound). */
class PomodoroWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val phase = runCatching { PomodoroPhase.valueOf(inputData.getString(KEY_PHASE) ?: "") }.getOrDefault(PomodoroPhase.STUDY)
        notifyDone(applicationContext, phase)
        return Result.success()
    }

    companion object {
        const val WORK = "pomodoro"
        const val KEY_PHASE = "phase"

        fun notifyDone(context: Context, finished: PomodoroPhase) {
            val (title, text) = if (finished == PomodoroPhase.STUDY) {
                R.string.pomodoro_study_done_title to R.string.pomodoro_study_done_text
            } else R.string.pomodoro_break_done_title to R.string.pomodoro_break_done_text
            Notifications.post(context, Notifications.ID_POMODORO, Notifications.CHANNEL_POMODORO, context.getString(title), context.getString(text))
        }
    }
}
