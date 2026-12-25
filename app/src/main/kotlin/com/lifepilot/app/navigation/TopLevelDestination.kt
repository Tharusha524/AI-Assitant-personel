package com.lifepilot.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.ui.graphics.vector.ImageVector
import com.lifepilot.app.R
import com.lifepilot.feature.assistant.navigation.AssistantRoute
import com.lifepilot.feature.calendar.navigation.CalendarRoute
import com.lifepilot.feature.dashboard.navigation.HomeRoute
import com.lifepilot.feature.settings.navigation.SettingsRoute
import com.lifepilot.feature.tasks.navigation.TasksRoute
import kotlin.reflect.KClass

enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @param:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(HomeRoute, HomeRoute::class, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    TASKS(TasksRoute, TasksRoute::class, R.string.nav_tasks, Icons.Filled.TaskAlt, Icons.Outlined.TaskAlt),
    CALENDAR(CalendarRoute, CalendarRoute::class, R.string.nav_calendar, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    ASSISTANT(AssistantRoute, AssistantRoute::class, R.string.nav_assistant, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    MORE(SettingsRoute, SettingsRoute::class, R.string.nav_more, Icons.Filled.MoreHoriz, Icons.Outlined.MoreHoriz),
}
