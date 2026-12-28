package com.lifepilot.core.notifications

import android.content.Context
import android.text.format.DateFormat
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.repository.HabitRepository
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.domain.voice.CheckIn
import com.lifepilot.domain.voice.CheckInKind
import com.lifepilot.domain.voice.CheckInMessage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Reads today's tasks and habits and words the check-in, for the notification and for RoboFace. */
class CheckInReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val tasks: TaskRepository,
    private val habits: HabitRepository,
    private val preferences: UserPreferencesRepository,
    private val time: TimeSource,
) {
    suspend fun read(kind: CheckInKind): CheckInMessage {
        val prefs = preferences.preferences.first()
        return CheckIn.message(
            kind = kind,
            tasks = tasks.observeTasks().first(),
            habits = habits.observeHabits().first(),
            today = time.today(),
            zone = time.zone(),
            firstDayOfWeek = prefs.firstDayOfWeek,
            is24Hour = when (prefs.timeFormat) {
                TimeFormat.SYSTEM -> DateFormat.is24HourFormat(context)
                TimeFormat.TWELVE_HOUR -> false
                TimeFormat.TWENTY_FOUR_HOUR -> true
            },
        )
    }
}
