package com.lifepilot.feature.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.getSystemService
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.notifications.ApplicationScope
import com.lifepilot.domain.model.TodayWidgetState
import com.lifepilot.domain.repository.AppLockRepository
import com.lifepilot.domain.repository.TaskRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the widget in step with the data. While the app process runs it watches the tasks and
 * the lock setting and redraws only when what the widget shows changes. No polling.
 */
@Singleton
class WidgetSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val tasks: TaskRepository,
    private val appLock: AppLockRepository,
    private val time: TimeSource,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private var started = false

    /** Bumped at midnight and on clock changes: "today" may be a different day. */
    private val dayChanges = MutableStateFlow(0)

    /**
     * What the widget shows, kept current. The widget watches this while it is drawn, so a
     * change made while it is still on screen (a tick, a new task) appears at once.
     */
    fun states(): Flow<TodayWidgetState> =
        combine(tasks.observeTasks(), appLock.settings.map { it.enabled }.distinctUntilChanged(), dayChanges) { all, locked, _ ->
            TodayWidgetState.from(all, locked, time.now(), time.zone())
        }.distinctUntilChanged()

    fun start() {
        if (started) return
        started = true
        // Wakes the widget up when it is not being drawn right now.
        scope.launch {
            states().collect { if (hasWidgets()) runCatching { TodayWidget().updateAll(context) } }
        }
    }

    suspend fun currentState(): TodayWidgetState =
        TodayWidgetState.from(tasks.observeTasks().first(), appLock.settings.first().enabled, time.now(), time.zone())

    suspend fun refreshNow() {
        dayChanges.update { it + 1 }
        if (!hasWidgets()) return
        runCatching { TodayWidget().updateAll(context) }
        MidnightRefresh.schedule(context)
    }

    private suspend fun hasWidgets(): Boolean =
        runCatching { GlanceAppWidgetManager(context).getGlanceIds(TodayWidget::class.java).isNotEmpty() }.getOrDefault(false)
}

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WidgetEntryPoint {
    fun widgetSync(): WidgetSync
    fun tasks(): TaskRepository

    @ApplicationScope
    fun scope(): CoroutineScope

    companion object {
        fun get(context: Context): WidgetEntryPoint =
            EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
    }
}

/**
 * Redraws the widget soon after midnight, so "today" moves on. The alarm does not wake the
 * phone: Android delivers it the next time the phone is awake anyway.
 */
internal object MidnightRefresh {
    const val ACTION = "com.lifepilot.action.WIDGET_MIDNIGHT"

    fun schedule(context: Context) {
        val manager = context.getSystemService<AlarmManager>() ?: return
        val zone = java.time.ZoneId.systemDefault()
        val nextMidnight = java.time.LocalDate.now(zone).plusDays(1).atStartOfDay(zone).plusMinutes(1)
        manager.set(AlarmManager.RTC, nextMidnight.toInstant().toEpochMilli(), pending(context))
    }

    fun cancel(context: Context) {
        context.getSystemService<AlarmManager>()?.cancel(pending(context))
    }

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, WidgetRefreshReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** Midnight, restart, app update, clock or time-zone change: redraw and set the next midnight. */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        val entryPoint = WidgetEntryPoint.get(context)
        val pending = goAsync()
        entryPoint.scope().launch {
            try {
                entryPoint.widgetSync().refreshNow()
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val HANDLED = setOf(
            MidnightRefresh.ACTION,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
    }
}
