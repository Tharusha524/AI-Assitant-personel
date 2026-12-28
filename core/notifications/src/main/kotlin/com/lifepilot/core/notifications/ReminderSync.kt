package com.lifepilot.core.notifications

import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.model.ReminderPlanner
import com.lifepilot.domain.model.SnoozeOption
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.reminderTrigger
import com.lifepilot.domain.repository.TaskRepository
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.domain.voice.RoboFaceSettingsRepository
import com.lifepilot.domain.voice.SpokenReminder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the alarms in step with the tasks. The rules (which reminders, when) live in
 * [ReminderPlanner] in the domain layer; this class only applies them to Android.
 *
 * It watches the task list while the app process runs, so every change made in the app moves
 * the alarms at once. Receivers call it directly too, because they can run without the UI.
 */
@Singleton
class ReminderSync @Inject constructor(
    private val tasks: TaskRepository,
    private val preferences: UserPreferencesRepository,
    private val alarms: ReminderAlarms,
    private val notifier: ReminderNotifier,
    private val time: TimeSource,
    private val roboFace: RoboFaceSettingsRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()

    /** Alarms set by this process: task id to time. Lets a sync touch only what changed. */
    private val scheduled = mutableMapOf<Long, Instant>()

    /**
     * Reminders shown by this process. The task list can arrive a moment before the "shown"
     * mark is saved; this stops such a list from taking down a reminder just posted.
     */
    private val shown = mutableMapOf<Long, Instant>()
    private var started = false

    fun start() {
        if (started) return
        started = true
        notifier.createChannel()
        scope.launch { tasks.observeTasks().collect { apply(it, force = false) } }
    }

    /**
     * Re-reads the tasks and sets every alarm again. [force] is for clock, time-zone and
     * reboot events, after which alarms already set may be wrong or gone.
     */
    suspend fun syncNow(force: Boolean = false) = apply(tasks.observeTasks().first(), force)

    /**
     * Called by the alarm. Shows the reminder if it is still wanted at this time, and returns
     * what to say aloud; null if nothing was shown.
     */
    suspend fun onAlarm(taskId: Long, at: Instant): SpokenReminder? {
        val task = tasks.observeTask(taskId).first()
        var fired: SpokenReminder? = null
        mutex.withLock {
            scheduled.remove(taskId)
            if (task != null && task.reminderTrigger(time.zone()) == at && task.lastReminderAt != at && shown[taskId] != at) {
                if (show(task, at)) fired = SpokenReminder.Task(task.title)
            }
        }
        syncNow()
        return fired
    }

    suspend fun snooze(taskId: Long, option: SnoozeOption) {
        val rhythm = preferences.preferences.first().dayRhythm
        tasks.snooze(taskId, option.until(time.now(), time.zone(), rhythm))
        notifier.cancel(taskId)
        syncNow()
    }

    private suspend fun apply(all: List<Task>, force: Boolean) = mutex.withLock {
        val zone = time.zone()
        val plan = ReminderPlanner.plan(all, time.now(), zone)

        val wanted = plan.upcoming.associate { it.taskId to it.at }
        if (force) scheduled.clear()
        for ((taskId, at) in wanted) {
            if (scheduled[taskId] != at) {
                alarms.set(taskId, at)
                scheduled[taskId] = at
            }
        }
        (scheduled.keys - wanted.keys).forEach { taskId ->
            alarms.cancel(taskId)
            scheduled.remove(taskId)
        }

        val byId = all.associateBy { it.id }
        plan.missed
            .filter { shown[it.taskId] != it.at }
            .forEach { missed -> byId[missed.taskId]?.let { show(it, missed.at) } }

        // Take down reminders whose task was completed, deleted, moved or snoozed since.
        val onScreen = notifier.shownNotificationIds()
        if (onScreen.isNotEmpty()) {
            val stillValid = all
                .filter { task ->
                    val trigger = task.reminderTrigger(zone)
                    trigger != null && (trigger == task.lastReminderAt || trigger == shown[task.id])
                }
                .map { ReminderIntents.intId(it.id) }
                .toSet()
            (onScreen - stillValid).forEach(notifier::cancelByNotificationId)
        }
    }

    /** Call with [mutex] held. False when notifications are turned off. */
    private suspend fun show(task: Task, at: Instant): Boolean {
        val prefs = preferences.preferences.first()
        val visible = notifier.show(task, time.today(), prefs.timeFormat, openRoboFace = roboFace.settings.first().openFromReminders)
        shown[task.id] = at
        // Recorded even when notifications are off, so the reminder does not pop up later
        // as "missed" once they are turned on.
        tasks.markReminderShown(task.id, at)
        return visible
    }
}
