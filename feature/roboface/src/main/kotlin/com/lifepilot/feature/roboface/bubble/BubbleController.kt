package com.lifepilot.feature.roboface.bubble

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import com.lifepilot.core.notifications.ApplicationScope
import com.lifepilot.core.notifications.ReminderPermissions
import com.lifepilot.domain.voice.RoboFaceSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts the bubble when the user has turned it on and Android allows it. It looks again each
 * time the app's process starts (also after a restart of the phone, when the alarms are set
 * again) and each time the app is opened or left. [BubbleService] stops itself.
 */
@Singleton
class BubbleController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: RoboFaceSettingsRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val _appOpen = MutableStateFlow(false)

    /** Whether LifePilot itself is on screen; the bubble hides then. */
    internal val appOpen: StateFlow<Boolean> = _appOpen.asStateFlow()

    @Volatile
    internal var serviceRunning = false

    fun start(application: Application) {
        application.registerActivityLifecycleCallbacks(object : OnlyStartAndStop() {
            private var started = 0
            override fun onActivityStarted(activity: Activity) {
                started++
                _appOpen.value = true
            }

            override fun onActivityStopped(activity: Activity) {
                started--
                _appOpen.value = started > 0
            }
        })
        scope.launch {
            combine(repository.settings.map { it.bubble }.distinctUntilChanged(), appOpen) { on, _ -> on }.collect { on ->
                if (on && !serviceRunning && ReminderPermissions.overlayAllowed(context)) startService()
            }
        }
    }

    private fun startService() {
        try {
            ContextCompat.startForegroundService(context, Intent(context, BubbleService::class.java))
        } catch (e: IllegalStateException) {
            // Android does not allow it from the background right now; the next look tries again.
            Log.i("Bubble", "Not started now: ${e.message}")
        }
    }

    private abstract class OnlyStartAndStop : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
