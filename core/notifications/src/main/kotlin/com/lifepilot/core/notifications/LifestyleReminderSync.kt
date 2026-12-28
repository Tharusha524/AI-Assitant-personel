package com.lifepilot.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lifepilot.core.common.TimeSource
import com.lifepilot.domain.lifestyle.LifestyleRepository
import com.lifepilot.domain.lifestyle.LifestyleSchedule
import com.lifepilot.domain.lifestyle.LifestyleStats
import com.lifepilot.domain.lifestyle.Medication
import com.lifepilot.domain.model.UserPreferences
import com.lifepilot.domain.model.minuteOfDayToLocalTime
import com.lifepilot.domain.model.toMinuteOfDay
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.domain.voice.SpokenReminder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lifestyle reminders: one alarm per medicine for its next untaken dose, one for water (every few
 * hours while awake, until the day's goal is met) and one before bedtime. Works like
 * [HabitReminderSync]; every alarm re-checks the data before it shows anything.
 */
@Singleton
class LifestyleReminderSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val lifestyle: LifestyleRepository,
    private val preferences: UserPreferencesRepository,
    private val time: TimeSource,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private val manager = NotificationManagerCompat.from(context)

    /** Alarms set by this process: key to time. Keys are "med:<id>", "water" and "bedtime". */
    private val scheduled = mutableMapOf<String, Instant>()

    /** The dose each medicine's notification is showing, so it can be taken down once taken. */
    private val shownDose = mutableMapOf<Long, LifestyleSchedule.Dose>()
    private var started = false

    fun start() {
        if (started) return
        started = true
        createChannel()
        val today = time.today()
        scope.launch {
            // These only say "something changed"; apply() reads fresh data for the current day.
            combine(
                preferences.preferences,
                lifestyle.observeMedications(),
                lifestyle.observeDoses(today.minusDays(1), today.plusDays(2)),
                lifestyle.observeWater(today.minusDays(1), today.plusDays(2)),
            ) { _, _, _, _ -> Unit }.collect { runCatching { apply(force = false) } }
        }
    }

    /** [force] is for restart, clock and time-zone events, after which alarms may be gone. */
    suspend fun syncNow(force: Boolean = false) = apply(force)

    /** Returns what to say aloud; null if nothing was shown. */
    suspend fun onAlarm(kind: String, id: Long, at: Instant): SpokenReminder? {
        var fired: SpokenReminder? = null
        mutex.withLock {
            scheduled.remove(key(kind, id))
            val prefs = preferences.preferences.first()
            when (kind) {
                KIND_MEDICATION -> {
                    val med = lifestyle.observeMedication(id).first()
                    val zoned = at.atZone(time.zone())
                    val dose = LifestyleSchedule.Dose(zoned.toLocalDate(), zoned.toLocalTime().withSecond(0).withNano(0), at)
                    if (med != null && med.active && dose.time in med.times && !isTaken(med.id, dose.date, dose.time) && med.lastReminderAt != at) {
                        showMedication(med, dose)
                        fired = SpokenReminder.Medicine
                    }
                }
                KIND_WATER -> {
                    val settings = prefs.lifestyle
                    val today = time.today()
                    val drunk = LifestyleStats.waterOn(today, lifestyle.observeWater(today, today).first())
                    if (settings.waterReminderHours != null && drunk < settings.waterGoalMl) {
                        showWater(drunk, prefs)
                        fired = SpokenReminder.Water
                    }
                }
                KIND_BEDTIME -> prefs.lifestyle.bedtimeReminderMinutes?.let { minutes ->
                    showBedtime(prefs)
                    fired = SpokenReminder.Bedtime(minutes)
                }
            }
        }
        apply(force = false)
        return fired.takeIf { ReminderNotifier.notificationsAllowed(context) }
    }

    /** The "Taken" button on a medicine reminder. */
    suspend fun markTaken(medicationId: Long, date: LocalDate, time: LocalTime) {
        lifestyle.markTaken(medicationId, date, time)
        manager.cancel(TAG_MEDICATION, ReminderIntents.intId(medicationId))
        apply(force = false)
    }

    /** The "+1 glass" button on a water reminder. */
    suspend fun drinkGlass() {
        val glass = preferences.preferences.first().lifestyle.glassMl
        lifestyle.addWater(glass, time.today())
        manager.cancel(TAG_WATER, 0)
        apply(force = false)
    }

    private suspend fun isTaken(medicationId: Long, date: LocalDate, time: LocalTime): Boolean =
        lifestyle.observeDoses(date, date).first().any { it.medicationId == medicationId && it.time == time }

    private suspend fun apply(force: Boolean) = mutex.withLock {
        val now = time.zonedNow()
        val today = now.toLocalDate()
        val prefs = preferences.preferences.first()
        val settings = prefs.lifestyle
        val meds = lifestyle.observeMedications().first()
        val doses = lifestyle.observeDoses(today.minusDays(1), today.plusDays(1)).first()
            .map { Triple(it.medicationId, it.date, it.time) }.toSet()
        val water = lifestyle.observeWater(today.minusDays(1), today.plusDays(1)).first()
        if (force) scheduled.clear()

        val wanted = mutableMapOf<String, Pair<Instant, Intent>>()
        meds.forEach { med ->
            LifestyleSchedule.nextDose(now, med) { d, t -> Triple(med.id, d, t) in doses }?.let { dose ->
                wanted[key(KIND_MEDICATION, med.id)] = dose.at to fireIntent(KIND_MEDICATION, med.id, dose.at)
            }
        }
        settings.waterReminderHours?.let { hours ->
            LifestyleSchedule.nextWaterReminder(now, prefs.dayRhythm, hours) { day -> LifestyleStats.waterOn(day, water) >= settings.waterGoalMl }
                ?.let { wanted[KIND_WATER] = it to fireIntent(KIND_WATER, 0, it) }
        }
        settings.bedtimeReminderMinutes?.let { minutes ->
            val at = LifestyleSchedule.nextBedtimeReminder(now, prefs.dayRhythm.sleepTime, minutes)
            wanted[KIND_BEDTIME] = at to fireIntent(KIND_BEDTIME, 0, at)
        }

        for ((key, value) in wanted) {
            val (at, intent) = value
            if (scheduled[key] != at) {
                Alarms.set(context, at, Alarms.broadcast(context, requestCode(key), intent))
                scheduled[key] = at
            }
        }
        (scheduled.keys - wanted.keys).toList().forEach { key ->
            val (kind, id) = parseKey(key)
            Alarms.cancel(context, requestCode(key), fireIntent(kind, id, at = null))
            scheduled.remove(key)
        }

        // After a restart or clock change a medicine alarm may have been lost: show a dose from
        // the last couple of hours that was neither taken nor shown.
        if (force) {
            meds.forEach { med ->
                val missed = LifestyleSchedule.missedDose(now.minus(MISSED_WINDOW), now, med) { d, t -> Triple(med.id, d, t) in doses }
                if (missed != null && med.lastReminderAt != missed.at) showMedication(med, missed)
            }
        }

        // Take down notifications that no longer apply.
        val byId = meds.associateBy { it.id }
        shownIds(TAG_MEDICATION).forEach { notificationId ->
            val med = meds.firstOrNull { ReminderIntents.intId(it.id) == notificationId }
            val dose = med?.let { shownDose[it.id] }
            if (med == null || !med.active || (dose != null && Triple(med.id, dose.date, dose.time) in doses)) {
                manager.cancel(TAG_MEDICATION, notificationId)
            }
        }
        shownDose.keys.retainAll(byId.keys)
        if (settings.waterReminderHours == null || LifestyleStats.waterOn(today, water) >= settings.waterGoalMl) manager.cancel(TAG_WATER, 0)
        if (settings.bedtimeReminderMinutes == null) manager.cancel(TAG_BEDTIME, 0)
    }

    /** Call with [mutex] held. */
    private suspend fun showMedication(med: Medication, dose: LifestyleSchedule.Dose) {
        val id = ReminderIntents.intId(med.id)
        val timeText = dose.time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        notify(
            TAG_MEDICATION,
            id,
            NotificationCompat.Builder(context, CHANNEL_HEALTH)
                .setContentTitle(context.getString(R.string.core_notifications_medication_title, med.name))
                .setContentText(listOf(med.dose, timeText).filter { it.isNotBlank() }.joinToString(" · "))
                .setOngoing(false)
                .addAction(0, context.getString(R.string.core_notifications_medication_taken), takenIntent(med.id, dose)),
        )
        shownDose[med.id] = dose
        lifestyle.markReminderShown(med.id, dose.at)
    }

    private fun showWater(drunkMl: Int, prefs: UserPreferences) {
        val s = prefs.lifestyle
        notify(
            TAG_WATER,
            0,
            NotificationCompat.Builder(context, CHANNEL_HEALTH)
                .setContentTitle(context.getString(R.string.core_notifications_water_title))
                .setContentText(context.getString(R.string.core_notifications_water_text, drunkMl, s.waterGoalMl))
                .addAction(0, context.getString(R.string.core_notifications_water_drink, s.glassMl), drinkIntent()),
        )
    }

    private fun showBedtime(prefs: UserPreferences) {
        val minutes = prefs.lifestyle.bedtimeReminderMinutes ?: return
        val sleep = prefs.dayRhythm.sleepTime.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        notify(
            TAG_BEDTIME,
            0,
            NotificationCompat.Builder(context, CHANNEL_HEALTH)
                .setContentTitle(context.resources.getQuantityString(R.plurals.core_notifications_bedtime_title, minutes, minutes))
                .setContentText(context.getString(R.string.core_notifications_bedtime_text, sleep)),
        )
    }

    private fun notify(tag: String, id: Int, builder: NotificationCompat.Builder) {
        if (!ReminderNotifier.notificationsAllowed(context)) return
        builder.setSmallIcon(R.drawable.ic_stat_habit)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
        ReminderIntents.openScreen(context, ReminderIntents.SCREEN_LIFESTYLE)?.let { open ->
            builder.setContentIntent(
                PendingIntent.getActivity(context, ("open-$tag-$id").hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
        }
        try {
            manager.notify(tag, id, builder.build())
        } catch (_: SecurityException) {
            // Notifications were turned off a moment ago.
        }
    }

    private fun shownIds(tag: String): List<Int> =
        context.getSystemService(NotificationManager::class.java)?.activeNotifications?.filter { it.tag == tag }?.map { it.id }.orEmpty()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_HEALTH,
            context.getString(R.string.core_notifications_channel_health),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.core_notifications_channel_health_desc) }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun fireIntent(kind: String, id: Long, at: Instant?) = Intent(context, LifestyleReminderReceiver::class.java).apply {
        action = ACTION_FIRE
        data = Uri.parse("lifepilot://lifestyle/$kind/$id")
        putExtra(EXTRA_KIND, kind)
        putExtra(EXTRA_ID, id)
        if (at != null) putExtra(ReminderIntents.EXTRA_TRIGGER_AT, at.toEpochMilli())
    }

    private fun takenIntent(medicationId: Long, dose: LifestyleSchedule.Dose): PendingIntent = Alarms.broadcast(
        context,
        ReminderIntents.intId(medicationId),
        Intent(context, LifestyleReminderReceiver::class.java).apply {
            action = ACTION_TAKEN
            data = Uri.parse("lifepilot://lifestyle/medication/$medicationId/taken")
            putExtra(EXTRA_ID, medicationId)
            putExtra(EXTRA_DAY, dose.date.toEpochDay())
            putExtra(EXTRA_MINUTE, dose.time.toMinuteOfDay())
        },
    )

    private fun drinkIntent(): PendingIntent = Alarms.broadcast(
        context,
        0,
        Intent(context, LifestyleReminderReceiver::class.java).apply {
            action = ACTION_DRINK
            data = Uri.parse("lifepilot://lifestyle/water/drink")
        },
    )

    companion object {
        const val CHANNEL_HEALTH = "health_reminders"
        internal const val KIND_MEDICATION = "medication"
        internal const val KIND_WATER = "water"
        internal const val KIND_BEDTIME = "bedtime"
        private const val TAG_MEDICATION = "medication"
        private const val TAG_WATER = "water"
        private const val TAG_BEDTIME = "bedtime"
        internal const val ACTION_FIRE = "com.lifepilot.action.LIFESTYLE_FIRE"
        internal const val ACTION_TAKEN = "com.lifepilot.action.MEDICATION_TAKEN"
        internal const val ACTION_DRINK = "com.lifepilot.action.WATER_DRINK"
        internal const val EXTRA_KIND = "com.lifepilot.extra.LIFESTYLE_KIND"
        internal const val EXTRA_ID = "com.lifepilot.extra.LIFESTYLE_ID"
        internal const val EXTRA_DAY = "com.lifepilot.extra.DAY"
        internal const val EXTRA_MINUTE = "com.lifepilot.extra.MINUTE"
        private val MISSED_WINDOW: Duration = Duration.ofHours(2)

        private fun key(kind: String, id: Long) = if (kind == KIND_MEDICATION) "med:$id" else kind

        private fun parseKey(key: String): Pair<String, Long> =
            if (key.startsWith("med:")) KIND_MEDICATION to key.removePrefix("med:").toLong() else key to 0L

        /** Each intent has its own data URI, so the request code only needs to be stable. */
        private fun requestCode(key: String) = key.hashCode()

        internal fun minuteToTime(minute: Int): LocalTime = minuteOfDayToLocalTime(minute)
    }
}
