package com.studybuddy.parent

import android.app.Application
import com.studybuddy.parent.alerts.AlertWorker
import com.studybuddy.parent.alerts.Alerts

/** Sets up the alert notifications and the background check. */
class ParentApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Alerts.createChannel(this)
        AlertWorker.schedule(this)
    }
}
