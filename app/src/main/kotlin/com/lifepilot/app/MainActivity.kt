package com.lifepilot.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.app.ui.LifePilotApp
import com.lifepilot.core.designsystem.theme.LifePilotTheme
import com.lifepilot.core.designsystem.theme.isDark
import com.lifepilot.core.notifications.ReminderIntents
import com.lifepilot.feature.onboarding.OnboardingScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainActivityViewModel by viewModels()

    /** A task to open, from a tapped reminder. Cleared once the editor is shown. */
    private val taskToOpen = MutableStateFlow<Long?>(null)

    /** A screen to open ("habits" or "focus"), from a tapped habit or focus notification. */
    private val screenToOpen = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Only a fresh launch: after rotation the editor is already on the back stack.
        if (savedInstanceState == null) readTaskToOpen(intent)
        // Keep the splash until preferences are read, so the wrong theme never flashes.
        splashScreen.setKeepOnScreenCondition { viewModel.uiState.value is MainUiState.Loading }
        enableEdgeToEdge()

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
        }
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
