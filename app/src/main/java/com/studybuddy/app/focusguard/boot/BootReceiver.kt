package com.studybuddy.app.focusguard.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.studybuddy.app.core.work.ReminderScheduler
import com.studybuddy.app.core.work.workerEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Restarts Focus Guard (and study reminders) after the phone reboots or the app updates. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val ep = context.workerEntryPoint()
                runCatching { ep.focusController().sync() }
                val user = ep.settings().userNow()
                if (user.remindersEnabled) ReminderScheduler.schedule(context, user.reminderHour)
            } finally {
                pending.finish()
            }
        }
    }
}
