package com.lifepilot.core.notifications

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps alarms and notifications right when all data is replaced at once (restore) or deleted.
 * The reminder syncs already follow database changes; this makes sure they have run, and stops
 * a focus session first so it is not left counting down for data that is gone.
 */
@Singleton
class DataReplacement @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val reminders: ReminderSync,
    private val habits: HabitReminderSync,
    private val lifestyle: LifestyleReminderSync,
    private val focus: FocusTimerController,
) {
    suspend fun beforeReplacing() {
        runCatching { focus.stop() }
    }

    /** With [clearNotifications], every LifePilot notification is taken down (delete all data). */
    suspend fun afterReplacing(clearNotifications: Boolean) {
        if (clearNotifications) NotificationManagerCompat.from(context).cancelAll()
        runCatching { reminders.syncNow() }
        runCatching { habits.syncNow() }
        runCatching { lifestyle.syncNow(force = true) }
        runCatching { focus.restore() }
    }
}
