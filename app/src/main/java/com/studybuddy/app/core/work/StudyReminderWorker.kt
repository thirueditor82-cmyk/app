package com.studybuddy.app.core.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.studybuddy.app.R
import com.studybuddy.app.core.data.db.PlannerDao
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.core.notifications.Notifications
import com.studybuddy.app.core.util.Dates
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Lets WorkManager workers and receivers reach Hilt singletons. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WorkerEntryPoint {
    fun plannerDao(): PlannerDao
    fun settings(): SettingsRepository
    fun focusController(): com.studybuddy.app.focusguard.FocusGuardController
    fun studyTimeTracker(): com.studybuddy.app.core.study.StudyTimeTracker
    fun parentLink(): com.studybuddy.app.parent.ParentLink
}

fun Context.workerEntryPoint(): WorkerEntryPoint =
    EntryPointAccessors.fromApplication(applicationContext, WorkerEntryPoint::class.java)

/** Daily study reminder listing today's planner tasks. */
class StudyReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ep = applicationContext.workerEntryPoint()
        if (!ep.settings().userNow().remindersEnabled) return Result.success()
        val items = ep.plannerDao().itemsFor(Dates.todayKey()).filter { !it.done }
        val text = if (items.isEmpty()) {
            applicationContext.getString(R.string.reminder_generic)
        } else {
            applicationContext.getString(
                R.string.reminder_plan,
                items.joinToString(" · ") { "${it.subject} ${Dates.minutesLabel(it.minutes)}" },
            )
        }
        Notifications.post(
            applicationContext, Notifications.ID_REMINDER, Notifications.CHANNEL_REMINDERS,
            applicationContext.getString(R.string.reminder_title), text,
        )
        return Result.success()
    }
}

object ReminderScheduler {
    private const val WORK = "study_reminder"

    /** Schedules the reminder every day at [hour]:00. */
    fun schedule(context: Context, hour: Int) {
        val now = LocalDateTime.now()
        var next = now.withHour(hour).withMinute(0).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMinutes()
        val request = PeriodicWorkRequestBuilder<StudyReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delay, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(WORK)
}
