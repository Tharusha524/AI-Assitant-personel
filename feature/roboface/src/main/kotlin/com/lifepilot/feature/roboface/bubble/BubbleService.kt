package com.lifepilot.feature.roboface.bubble

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.lifepilot.agent.presence.PresenceFeed
import com.lifepilot.core.notifications.ApplicationScope
import com.lifepilot.core.notifications.ReminderIntents
import com.lifepilot.core.notifications.ReminderPermissions
import com.lifepilot.domain.voice.RoboFaceSettingsRepository
import com.lifepilot.feature.roboface.FaceRenderer
import com.lifepilot.feature.roboface.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Keeps the floating bubble on screen while LifePilot is closed. Android only lets a window stay
 * over other apps for long from a service with a notification, so there is a quiet one. The
 * service watches the assistant's shared state and draws it; it never runs the AI or the
 * microphone. It stops itself when the bubble is turned off or no longer allowed.
 */
@AndroidEntryPoint
class BubbleService : Service() {
    @Inject lateinit var repository: RoboFaceSettingsRepository
    @Inject lateinit var feed: PresenceFeed
    @Inject lateinit var controller: BubbleController

    /** Saving a choice must outlive this service. */
    @Inject
    @field:ApplicationScope
    lateinit var appScope: CoroutineScope

    private val scope = MainScope()
    private var work: Job? = null
    private var window: BubbleWindow? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        controller.serviceRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (e: IllegalStateException) {
            // Android restarted the service at a moment it may not run; opening the app starts it again.
            Log.i("Bubble", "Not allowed to run now: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }
        // Only now, because a service must not stop before it has shown its notification.
        if (work == null) work = scope.launch { run() }
        if (intent?.action == ACTION_TURN_OFF) turnOff()
        return START_STICKY
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun run() {
        val density = resources.displayMetrics.density
        val renderer = withContext(Dispatchers.Default) { FaceRenderer.get(density) }
        val bubble = BubbleWindow(this, renderer, ::openRoboFace, { place -> appScope.launch { repository.setBubblePlace(place) } }, ::turnOff)
        window = bubble
        scope.launch { feed.state.collect { bubble.presence = it } }
        // Waits a moment after the app closes, so turning the phone does not make it flash.
        val appOpen = controller.appOpen.mapLatest { open -> if (!open) delay(LEAVE_MS); open }
        combine(repository.settings.map { it.bubble }.distinctUntilChanged(), appOpen) { on, open -> on to open }.collect { (on, open) ->
            when {
                !on || !ReminderPermissions.overlayAllowed(this) -> stopSelf()
                open -> bubble.hide()
                !bubble.show(repository.settings.first().bubblePlace) -> stopSelf()
            }
        }
    }

    private fun openRoboFace() {
        ReminderIntents.openScreen(this, ReminderIntents.SCREEN_ROBOFACE_HOME)?.let(::startActivity)
    }

    private fun turnOff() {
        window?.hide()
        appScope.launch { repository.setBubble(false) }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        window?.onScreenChanged()
    }

    override fun onDestroy() {
        controller.serviceRunning = false
        scope.cancel()
        window?.hide()
        window = null
        super.onDestroy()
    }

    private fun notification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL, getString(R.string.feature_roboface_bubble), NotificationManager.IMPORTANCE_LOW).apply {
                description = getString(R.string.feature_roboface_bubble_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
        val fixed = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val off = PendingIntent.getService(this, 0, Intent(this, BubbleService::class.java).setAction(ACTION_TURN_OFF), fixed)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_bubble)
            .setContentTitle(getString(R.string.feature_roboface_bubble_on))
            .setContentText(getString(R.string.feature_roboface_bubble_on_desc))
            .setContentIntent(
                ReminderIntents.openScreen(this, ReminderIntents.SCREEN_ROBOFACE_HOME)?.let { PendingIntent.getActivity(this, 0, it, fixed) },
            )
            .addAction(0, getString(R.string.feature_roboface_bubble_off), off)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .build()
    }

    private companion object {
        const val CHANNEL = "roboface_bubble"

        /** Reminder notifications use their task's id, so this one is far away from them. */
        const val NOTIFICATION_ID = -105_004
        const val ACTION_TURN_OFF = "com.lifepilot.action.BUBBLE_OFF"
        const val LEAVE_MS = 400L
    }
}
