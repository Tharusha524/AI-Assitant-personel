package com.lifepilot.app

import android.app.Application
import com.lifepilot.core.notifications.ReminderSync
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class LifePilotApplication : Application() {

    @Inject lateinit var reminderSync: ReminderSync

    override fun onCreate() {
        super.onCreate()
        // Keeps reminder alarms in step with the tasks for as long as the process runs.
        reminderSync.start()
    }
}
