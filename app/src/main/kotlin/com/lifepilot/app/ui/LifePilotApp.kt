package com.lifepilot.app.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lifepilot.app.navigation.TopLevelDestination
import com.lifepilot.feature.assistant.navigation.assistantScreen
import com.lifepilot.feature.calendar.navigation.calendarScreen
import com.lifepilot.feature.dashboard.navigation.HomeRoute
import com.lifepilot.feature.dashboard.navigation.homeScreen
import com.lifepilot.feature.settings.navigation.settingsScreen
import com.lifepilot.feature.tasks.navigation.TaskEditorRoute
import com.lifepilot.feature.tasks.navigation.navigateToTaskEditor
import com.lifepilot.feature.tasks.navigation.taskEditorScreen
import com.lifepilot.feature.tasks.navigation.tasksScreen
import kotlin.reflect.KClass

/**
 * The main shell. NavigationSuiteScaffold shows a bottom bar on phones and a side rail on
 * wider screens (tablets, landscape), so the layout adapts without extra code.
 */
@Composable
fun LifePilotApp(navController: NavHostController = rememberNavController()) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    // A phone held sideways has little height: use a side rail instead of a bottom bar.
    val adaptiveInfo = currentWindowAdaptiveInfo()
    val onFullScreenPage = currentDestination.isInHierarchy(TaskEditorRoute::class)
    val layoutType = when {
        // The task editor uses the whole screen.
        onFullScreenPage -> NavigationSuiteType.None
        !adaptiveInfo.windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND) ->
            NavigationSuiteType.NavigationRail
        else -> NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(adaptiveInfo)
    }

    NavigationSuiteScaffold(
        layoutType = layoutType,
        navigationSuiteItems = {
            TopLevelDestination.entries.forEach { destination ->
                val selected = currentDestination.isInHierarchy(destination.routeClass)
                item(
                    selected = selected,
                    onClick = { navController.navigateToTopLevel(destination) },
                    icon = {
                        Icon(
                            if (selected) destination.selectedIcon else destination.unselectedIcon,
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(destination.labelRes)) },
                )
            }
        },
    ) {
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
        ) {
            homeScreen(
                onOpenTask = { navController.navigateToTaskEditor(it) },
                onAddTask = { navController.navigateToTaskEditor(dueToday = true) },
                onSeeAllTasks = { navController.navigateToTopLevel(TopLevelDestination.TASKS) },
            )
            tasksScreen(
                onOpenTask = { navController.navigateToTaskEditor(it) },
                onAddTask = { navController.navigateToTaskEditor() },
            )
            taskEditorScreen(
                onClose = { navController.popBackStack() },
                // After "Duplicate", replace the editor with one for the copy.
                onOpenTask = { id ->
                    navController.popBackStack()
                    navController.navigateToTaskEditor(id)
                },
            )
            calendarScreen()
            assistantScreen()
            settingsScreen()
        }
    }
}

private fun NavDestination?.isInHierarchy(route: KClass<*>): Boolean =
    this?.hierarchy?.any { it.hasRoute(route) } ?: false

private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        // One copy of each tab on the back stack; each tab keeps its own state.
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
