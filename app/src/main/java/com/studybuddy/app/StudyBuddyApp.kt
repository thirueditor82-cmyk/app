package com.studybuddy.app

import android.app.Application
import com.studybuddy.app.core.notifications.Notifications
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class StudyBuddyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
    }
}
