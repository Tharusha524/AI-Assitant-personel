package com.lifepilot.feature.calendar.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.lifepilot.feature.calendar.CalendarScreen
import com.lifepilot.feature.calendar.plan.PlanScreen
import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data object CalendarRoute

/** Plan my day. [epochDay] null means today. */
@Serializable
data class PlanRoute(val epochDay: Long? = null)

fun NavController.navigateToPlan(date: LocalDate? = null) {
    navigate(PlanRoute(date?.toEpochDay()))
}

fun NavGraphBuilder.calendarScreen(
    onOpenTask: (Long) -> Unit,
    onAddTask: (LocalDate) -> Unit,
    onPlanDay: (LocalDate) -> Unit,
) {
    composable<CalendarRoute> { CalendarScreen(onOpenTask = onOpenTask, onAddTask = onAddTask, onPlanDay = onPlanDay) }
}

fun NavGraphBuilder.planScreen(onBack: () -> Unit, onOpenTask: (Long) -> Unit) {
    composable<PlanRoute> { PlanScreen(onBack = onBack, onOpenTask = onOpenTask) }
}
