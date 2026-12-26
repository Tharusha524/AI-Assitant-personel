package com.lifepilot.app

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.app.ui.LifePilotApp
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.core.designsystem.theme.isDark
import com.lifepilot.core.notifications.ReminderIntents
import com.lifepilot.feature.onboarding.OnboardingScreen
import com.lifepilot.feature.settings.lock.AppLockController
import com.lifepilot.feature.settings.lock.AppLockScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    private val viewModel: MainActivityViewModel by viewModels()

    @Inject
    lateinit var appLock: AppLockController

    /** A task to open, from a tapped reminder. Cleared once the editor is shown. */
    private val taskToOpen = MutableStateFlow<Long?>(null)

    /** A screen to open ("habits" or "focus"), from a tapped habit or focus notification. */
    private val screenToOpen = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Only a fresh launch: after rotation the editor is already on the back stack.
        if (savedInstanceState == null) readTaskToOpen(intent)
        // Keep the splash until preferences and the lock state are read, so neither the wrong
        // theme nor the app behind the lock ever flashes.
        splashScreen.setKeepOnScreenCondition { viewModel.uiState.value is MainUiState.Loading || appLock.locked.value == null }
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // With the lock on, recent apps shows a blank card instead of the user's tasks.
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.CREATED) {
                    appLock.settings.collect { setRecentsScreenshotEnabled(it?.enabled != true) }
                }
            }
        }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val prefs = (state as? MainUiState.Ready)?.preferences ?: return@setContent
            val darkTheme = prefs.themeMode.isDark()

            DisposableEffect(darkTheme) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            LifePilotTheme(
                darkTheme = darkTheme,
                accent = prefs.accent,
                dynamicColor = prefs.dynamicColor,
            ) {
                val openTaskId by taskToOpen.collectAsStateWithLifecycle()
                val openScreen by screenToOpen.collectAsStateWithLifecycle()
                val locked by appLock.locked.collectAsStateWithLifecycle()
                Box(Modifier.fillMaxSize()) {
                    // The app stays composed under the lock (so its place is kept) but is hidden
                    // from screen readers while locked.
                    Box(if (locked != false) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize()) {
                        Crossfade(targetState = prefs.onboardingCompleted, label = "onboarding") { done ->
                            if (done) {
                                LifePilotApp(
                                    openTaskId = openTaskId,
                                    onTaskOpened = { taskToOpen.value = null },
                                    openScreen = openScreen,
                                    onScreenOpened = { screenToOpen.value = null },
                                )
                            } else {
                                OnboardingScreen()
                            }
                        }
                    }
                    if (locked != false) AppLockScreen()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appLock.onForeground()
    }

    override fun onStop() {
        super.onStop()
        // Rotating the phone stops and starts the activity too; that is not leaving the app.
        if (!isChangingConfigurations) appLock.onBackground()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readTaskToOpen(intent)
    }

    private fun readTaskToOpen(intent: Intent?) {
        val id = intent?.getLongExtra(ReminderIntents.EXTRA_OPEN_TASK_ID, -1L) ?: -1L
        if (id > 0) taskToOpen.value = id
        intent?.getStringExtra(ReminderIntents.EXTRA_OPEN_SCREEN)?.let { screenToOpen.value = it }
    }
}
