package com.lifepilot.app.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.window.core.layout.WindowSizeClass
import com.lifepilot.app.navigation.TopLevelDestination
import com.lifepilot.core.notifications.ReminderIntents
import com.lifepilot.feature.assistant.navigation.AssistantHistoryRoute
import com.lifepilot.feature.assistant.navigation.AssistantMemoryRoute
import com.lifepilot.feature.assistant.navigation.AssistantModelsRoute
import com.lifepilot.feature.assistant.navigation.assistantScreens
import com.lifepilot.feature.assistant.navigation.navigateToAssistantMemory
import com.lifepilot.feature.assistant.navigation.navigateToAssistantModels
import com.lifepilot.feature.calendar.navigation.PlanRoute
import com.lifepilot.feature.calendar.navigation.calendarScreen
import com.lifepilot.feature.calendar.navigation.navigateToPlan
import com.lifepilot.feature.calendar.navigation.planScreen
import com.lifepilot.feature.dashboard.HomeGrowthActions
import com.lifepilot.feature.dashboard.navigation.HomeRoute
import com.lifepilot.feature.dashboard.navigation.homeScreen
import com.lifepilot.feature.focus.navigation.FocusRoute
import com.lifepilot.feature.focus.navigation.focusScreen
import com.lifepilot.feature.focus.navigation.navigateToFocus
import com.lifepilot.feature.goals.navigation.GoalDetailRoute
import com.lifepilot.feature.goals.navigation.GoalEditorRoute
import com.lifepilot.feature.goals.navigation.GoalsRoute
import com.lifepilot.feature.goals.navigation.goalScreens
import com.lifepilot.feature.goals.navigation.navigateToGoal
import com.lifepilot.feature.goals.navigation.navigateToGoalEditor
import com.lifepilot.feature.goals.navigation.navigateToGoals
import com.lifepilot.feature.habits.navigation.HabitEditorRoute
import com.lifepilot.feature.habits.navigation.HabitsRoute
import com.lifepilot.feature.habits.navigation.habitScreens
import com.lifepilot.feature.habits.navigation.navigateToHabitEditor
import com.lifepilot.feature.habits.navigation.navigateToHabits
import com.lifepilot.feature.finance.navigation.MoneyCategoriesRoute
import com.lifepilot.feature.finance.navigation.MoneyEntryRoute
import com.lifepilot.feature.finance.navigation.MoneyRoute
import com.lifepilot.feature.finance.navigation.SavingsRoute
import com.lifepilot.feature.finance.navigation.moneyScreens
import com.lifepilot.feature.analytics.navigation.AnalyticsRoute
import com.lifepilot.feature.documents.navigation.DocumentAiRoute
import com.lifepilot.feature.documents.navigation.DocumentRoute
import com.lifepilot.feature.documents.navigation.DocumentsRoute
import com.lifepilot.feature.documents.navigation.documentScreens
import com.lifepilot.feature.documents.navigation.navigateToDocuments
import com.lifepilot.feature.roboface.navigation.RoboFaceRoute
import com.lifepilot.feature.roboface.navigation.RoboFaceSettingsRoute
import com.lifepilot.feature.roboface.navigation.navigateToRoboFace
import com.lifepilot.feature.roboface.navigation.roboFaceScreens
import com.lifepilot.feature.study.navigation.StudyRoute
import com.lifepilot.feature.study.navigation.navigateToStudy
import com.lifepilot.feature.study.navigation.studyScreen
import com.lifepilot.feature.analytics.navigation.analyticsScreen
import com.lifepilot.feature.analytics.navigation.navigateToAnalytics
import com.lifepilot.feature.finance.navigation.navigateToMoney
import com.lifepilot.feature.lifestyle.navigation.LifestyleRoute
import com.lifepilot.feature.lifestyle.navigation.lifestyleScreen
import com.lifepilot.feature.lifestyle.navigation.navigateToLifestyle
import com.lifepilot.feature.notes.navigation.NoteEditorRoute
import com.lifepilot.feature.notes.navigation.NotesRoute
import com.lifepilot.feature.notes.navigation.navigateToNoteEditor
import com.lifepilot.feature.notes.navigation.navigateToNotes
import com.lifepilot.feature.notes.navigation.noteScreens
import com.lifepilot.feature.projects.navigation.ProjectDetailRoute
import com.lifepilot.feature.projects.navigation.ProjectEditorRoute
import com.lifepilot.feature.projects.navigation.ProjectsRoute
import com.lifepilot.feature.projects.navigation.navigateToProject
import com.lifepilot.feature.projects.navigation.navigateToProjectEditor
import com.lifepilot.feature.projects.navigation.navigateToProjects
import com.lifepilot.feature.projects.navigation.projectScreens
import com.lifepilot.feature.settings.MoreTools
import com.lifepilot.feature.settings.navigation.NoticesRoute
import com.lifepilot.feature.settings.navigation.settingsScreen
import com.lifepilot.feature.tasks.navigation.TaskEditorRoute
import com.lifepilot.feature.tasks.navigation.navigateToTaskEditor
import com.lifepilot.feature.tasks.navigation.taskEditorScreen
import com.lifepilot.feature.tasks.navigation.tasksScreen
import com.lifepilot.feature.widget.TodayWidgetPin
import kotlin.reflect.KClass

/**
 * The main shell. NavigationSuiteScaffold shows a bottom bar on phones and a side rail on
 * wider screens (tablets, landscape), so the layout adapts without extra code.
 */
@Composable
fun LifePilotApp(
    openTaskId: Long? = null,
    onTaskOpened: () -> Unit = {},
    openScreen: String? = null,
    onScreenOpened: () -> Unit = {},
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val context = LocalContext.current

    // A tapped reminder opens its task.
    LaunchedEffect(openTaskId) {
        if (openTaskId != null) {
            navController.navigateToTaskEditor(openTaskId)
            onTaskOpened()
        }
    }
    // A tapped habit or focus notification opens that screen.
    LaunchedEffect(openScreen) {
        when (openScreen) {
            ReminderIntents.SCREEN_HABITS -> navController.navigateToHabits()
            ReminderIntents.SCREEN_LIFESTYLE -> navController.navigateToLifestyle()
            ReminderIntents.SCREEN_ANALYTICS -> navController.navigateToAnalytics()
            ReminderIntents.SCREEN_FOCUS -> navController.navigateToFocus()
            ReminderIntents.SCREEN_NEW_TASK -> navController.navigateToTaskEditor(dueToday = true)
            ReminderIntents.SCREEN_ROBOFACE_HOME -> navController.navigateToRoboFace()
        }
        // A task reminder that opens RoboFace, if the user chose that.
        openScreen?.let(ReminderIntents::roboFaceTaskId)?.let { navController.navigateToRoboFace(it) }
        openScreen?.let(ReminderIntents::checkInKind)?.let { navController.navigateToRoboFace(checkIn = it) }
        if (openScreen != null) onScreenOpened()
    }
    val currentDestination = backStackEntry?.destination

    // A phone held sideways has little height: use a side rail instead of a bottom bar.
    val adaptiveInfo = currentWindowAdaptiveInfo()
    val onFullScreenPage = FULL_SCREEN_ROUTES.any { currentDestination.isInHierarchy(it) }
    val layoutType = when {
        // Editors, Plan my day and the tool pages use the whole screen.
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
                    label = { Text(stringResource(destination.labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                onPlanDay = { navController.navigateToPlan() },
                onAddReminder = { navController.navigateToTaskEditor(withReminder = true) },
                growth = HomeGrowthActions(
                    onStartFocus = { navController.navigateToFocus() },
                    onOpenHabits = { navController.navigateToHabits() },
                    onAddHabit = { navController.navigateToHabitEditor() },
                    onOpenGoals = { navController.navigateToGoals() },
                    onOpenGoal = { navController.navigateToGoal(it) },
                    onAddGoal = { navController.navigateToGoalEditor() },
                    onOpenNote = { navController.navigateToNoteEditor(it) },
                    onAskAssistant = { navController.navigateToTopLevel(TopLevelDestination.ASSISTANT) },
                ),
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
                onStartFocus = { navController.navigateToFocus(it) },
                onOpenNote = { navController.navigateToNoteEditor(it) },
                onAddNote = { taskId -> navController.navigateToNoteEditor(taskId = taskId) },
            )
            calendarScreen(
                onOpenTask = { navController.navigateToTaskEditor(it) },
                onAddTask = { date -> navController.navigateToTaskEditor(dueEpochDay = date.toEpochDay()) },
                onPlanDay = { date -> navController.navigateToPlan(date) },
            )
            planScreen(
                onBack = { navController.popBackStack() },
                onOpenTask = { navController.navigateToTaskEditor(it) },
            )
            assistantScreens(navController, onOpenRoboFace = { navController.navigateToRoboFace() })
            roboFaceScreens(
                navController,
                onOpenTask = { navController.navigateToTaskEditor(it) },
                onPlanDay = { date -> navController.navigateToPlan(date) },
            )
            settingsScreen(
                navController,
                MoreTools(
                    onOpenGoals = { navController.navigateToGoals() },
                    onOpenHabits = { navController.navigateToHabits() },
                    onOpenFocus = { navController.navigateToFocus() },
                    onOpenProjects = { navController.navigateToProjects() },
                    onOpenNotes = { navController.navigateToNotes() },
                    onOpenMoney = { navController.navigateToMoney() },
                    onOpenLifestyle = { navController.navigateToLifestyle() },
                    onOpenInsights = { navController.navigateToAnalytics() },
                    onOpenDocuments = { navController.navigateToDocuments() },
                    onOpenStudy = { navController.navigateToStudy() },
                    onOpenRoboFace = { navController.navigateToRoboFace() },
                    onOpenAiModels = { navController.navigateToAssistantModels() },
                    onOpenAiMemory = { navController.navigateToAssistantMemory() },
                    onAddWidget = if (TodayWidgetPin.isSupported(context)) {
                        { TodayWidgetPin.request(context) }
                    } else {
                        null
                    },
                ),
            )
            goalScreens(
                onBack = { navController.popBackStack() },
                onOpenGoal = { navController.navigateToGoal(it) },
                onEditGoal = { navController.navigateToGoalEditor(it) },
                onOpenTask = { navController.navigateToTaskEditor(it) },
                onAddTask = { goalId -> navController.navigateToTaskEditor(goalId = goalId) },
            )
            habitScreens(
                onBack = { navController.popBackStack() },
                onEditHabit = { navController.navigateToHabitEditor(it) },
            )
            focusScreen(
                onBack = { navController.popBackStack() },
                onOpenTask = { navController.navigateToTaskEditor(it) },
            )
            projectScreens(
                onBack = { navController.popBackStack() },
                onOpenProject = { navController.navigateToProject(it) },
                onEditProject = { navController.navigateToProjectEditor(it) },
                onOpenTask = { navController.navigateToTaskEditor(it) },
                onAddTask = { projectId -> navController.navigateToTaskEditor(projectId = projectId) },
                onOpenNote = { navController.navigateToNoteEditor(it) },
                onAddNote = { projectId -> navController.navigateToNoteEditor(projectId = projectId) },
            )
            moneyScreens(navController)
            lifestyleScreen(onBack = { navController.popBackStack() })
            analyticsScreen(onBack = { navController.popBackStack() })
            documentScreens(
                navController,
                onOpenNote = { navController.navigateToNoteEditor(it) },
                onOpenMemory = { navController.navigateToAssistantMemory() },
                onStudy = { id -> navController.navigateToStudy(id) },
                onOpenModels = { navController.navigateToAssistantModels() },
            )
            studyScreen(navController, onOpenModels = { navController.navigateToAssistantModels() })
            noteScreens(
                onBack = { navController.popBackStack() },
                onOpenNote = { navController.navigateToNoteEditor(it) },
                onNewNote = { navController.navigateToNoteEditor() },
            )
        }
    }
}

private val FULL_SCREEN_ROUTES: List<KClass<*>> = listOf(
    TaskEditorRoute::class,
    PlanRoute::class,
    GoalsRoute::class,
    GoalDetailRoute::class,
    GoalEditorRoute::class,
    HabitsRoute::class,
    HabitEditorRoute::class,
    FocusRoute::class,
    ProjectsRoute::class,
    ProjectDetailRoute::class,
    ProjectEditorRoute::class,
    NotesRoute::class,
    NoteEditorRoute::class,
    MoneyRoute::class,
    MoneyEntryRoute::class,
    MoneyCategoriesRoute::class,
    SavingsRoute::class,
    LifestyleRoute::class,
    AnalyticsRoute::class,
    DocumentsRoute::class,
    DocumentRoute::class,
    DocumentAiRoute::class,
    StudyRoute::class,
    AssistantHistoryRoute::class,
    AssistantMemoryRoute::class,
    AssistantModelsRoute::class,
    RoboFaceRoute::class,
    RoboFaceSettingsRoute::class,
    NoticesRoute::class,
)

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
