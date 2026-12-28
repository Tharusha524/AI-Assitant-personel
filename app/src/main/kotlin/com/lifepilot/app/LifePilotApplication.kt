package com.lifepilot.app

import android.app.Application
import com.lifepilot.core.notifications.ApplicationScope
import com.lifepilot.core.notifications.CheckInSync
import com.lifepilot.core.notifications.FocusTimerController
import com.lifepilot.core.notifications.HabitReminderSync
import com.lifepilot.core.notifications.LifestyleReminderSync
import com.lifepilot.core.notifications.ReminderSync
import com.lifepilot.core.notifications.WeeklyReportSync
import com.lifepilot.feature.roboface.bubble.BubbleController
import com.lifepilot.feature.widget.WidgetSync
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class LifePilotApplication : Application() {

    @Inject lateinit var reminderSync: ReminderSync

    @Inject lateinit var habitReminderSync: HabitReminderSync

    @Inject lateinit var lifestyleReminderSync: LifestyleReminderSync

    @Inject lateinit var weeklyReportSync: WeeklyReportSync

    @Inject lateinit var checkInSync: CheckInSync

    @Inject lateinit var focusTimer: FocusTimerController

    @Inject lateinit var widgetSync: WidgetSync

    @Inject lateinit var bubble: BubbleController

    @Inject
    @field:ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Keeps reminder alarms in step with tasks and habits for as long as the process runs.
        reminderSync.start()
        habitReminderSync.start()
        lifestyleReminderSync.start()
        weeklyReportSync.start()
        checkInSync.start()
        widgetSync.start()
        // Only does something when the user turned the floating bubble on.
        bubble.start(this)
        focusTimer.createChannels()
        // A focus session may have ended, or its notification been lost, while the app was closed.
        scope.launch { focusTimer.restore() }
    }
}
