package com.studybuddy.app.focusguard.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.studybuddy.app.core.work.workerEntryPoint
import java.util.concurrent.TimeUnit

/**
 * Every 15 minutes, restarts the Focus Guard monitor if the phone stopped it (many phone makers
 * stop background services to save battery). Does nothing when Focus Guard is off.
 */
class FocusWatchdogWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { applicationContext.workerEntryPoint().focusController().sync() }
        return Result.success()
    }

    companion object {
        private const val WORK = "focus_watchdog"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<FocusWatchdogWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK)
        }
    }
}
