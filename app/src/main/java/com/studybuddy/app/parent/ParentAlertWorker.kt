package com.studybuddy.app.parent

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.studybuddy.app.core.work.workerEntryPoint
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Delivers one "limit reached" alert to the parent, waiting for the internet if needed. */
class ParentAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = inputData.getString(KEY_APP) ?: return Result.success()
        val minutes = inputData.getInt(KEY_MINUTES, 0)
        val day = runCatching { LocalDate.parse(inputData.getString(KEY_DAY)) }.getOrNull() ?: return Result.success()
        if (day.isBefore(LocalDate.now().minusDays(1))) return Result.success() // too old to matter
        return runCatching { applicationContext.workerEntryPoint().parentLink().sendAlert(app, minutes, day) }
            .fold({ Result.success() }, { if (runAttemptCount < 8) Result.retry() else Result.success() })
    }

    companion object {
        private const val KEY_APP = "app"
        private const val KEY_MINUTES = "minutes"
        private const val KEY_DAY = "day"

        fun enqueue(context: Context, appLabel: String, limitMinutes: Int, day: LocalDate) {
            val request = OneTimeWorkRequestBuilder<ParentAlertWorker>()
                .setInputData(workDataOf(KEY_APP to appLabel, KEY_MINUTES to limitMinutes, KEY_DAY to day.toString()))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            // One per app per day: Focus Guard checks every few seconds, but only the first counts.
            WorkManager.getInstance(context)
                .enqueueUniqueWork("parent_alert_${day}_$appLabel", ExistingWorkPolicy.KEEP, request)
        }
    }
}
