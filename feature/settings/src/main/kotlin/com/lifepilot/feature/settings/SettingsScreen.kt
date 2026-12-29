package com.lifepilot.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.DayRhythmEditor
import com.lifepilot.core.designsystem.component.LpAccentPicker
import com.lifepilot.core.designsystem.component.LpSectionHeader
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.component.description
import com.lifepilot.core.designsystem.component.durationLabel
import com.lifepilot.core.designsystem.component.label
import com.lifepilot.core.designsystem.component.reminderLabel
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.theme.supportsDynamicColor
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.domain.model.SchedulingStrategy
import com.lifepilot.domain.model.ThemeMode
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.model.UserPreferences
import com.lifepilot.feature.settings.lock.SecuritySettingsRows
import java.time.DayOfWeek
import java.time.format.TextStyle

@Composable
fun SettingsScreen(tools: MoreTools = MoreTools(), viewModel: SettingsViewModel = hiltViewModel()) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    preferences?.let {
        SettingsContent(
            it,
            onUpdate = viewModel::update,
            tools = tools,
            securitySection = { SecuritySettingsRows() },
            dataSection = { DataSettingsRows() },
        )
    }
}

/** The tool pages listed at the top of the More tab. The app wires where they lead. */
data class MoreTools(
    val onOpenGoals: () -> Unit = {},
    val onOpenHabits: () -> Unit = {},
    val onOpenFocus: () -> Unit = {},
    val onOpenProjects: () -> Unit = {},
    val onOpenNotes: () -> Unit = {},
    val onOpenMoney: () -> Unit = {},
    val onOpenLifestyle: () -> Unit = {},
    val onOpenInsights: () -> Unit = {},
    val onOpenDocuments: () -> Unit = {},
    val onOpenStudy: () -> Unit = {},
    val onOpenRoboFace: () -> Unit = {},
    val onOpenAiModels: () -> Unit = {},
    val onOpenAiMemory: () -> Unit = {},
    /** Set by [com.lifepilot.feature.settings.navigation.settingsScreen]. */
    val onOpenNotices: () -> Unit = {},
    /** Adds the Today widget to the Home screen; null when the Home screen app cannot. */
    val onAddWidget: (() -> Unit)? = null,
)

private val FIRST_DAY_CHOICES = listOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    prefs: UserPreferences,
    onUpdate: ((UserPreferences) -> UserPreferences) -> Unit,
    modifier: Modifier = Modifier,
    tools: MoreTools = MoreTools(),
    /** Backup, restore and delete; a slot so this screen can be shown without Hilt in tests. */
    dataSection: @Composable () -> Unit = {},
    securitySection: @Composable () -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val locale = currentLocale()
    val appVersion = rememberAppVersion()

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_settings_title)) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = LpSpacing.l),
            ) {
                item { LpSectionHeader(stringResource(R.string.feature_settings_tools)) }
                item {
                    ToolRow(Icons.Outlined.EventRepeat, stringResource(R.string.feature_settings_tool_habits), stringResource(R.string.feature_settings_tool_habits_desc), tools.onOpenHabits, "more_habits")
                }
                item {
                    ToolRow(Icons.Outlined.Flag, stringResource(R.string.feature_settings_tool_goals), stringResource(R.string.feature_settings_tool_goals_desc), tools.onOpenGoals, "more_goals")
                }
                item {
                    ToolRow(Icons.Outlined.Folder, stringResource(R.string.feature_settings_tool_projects), stringResource(R.string.feature_settings_tool_projects_desc), tools.onOpenProjects, "more_projects")
                }
                item {
                    ToolRow(Icons.AutoMirrored.Outlined.StickyNote2, stringResource(R.string.feature_settings_tool_notes), stringResource(R.string.feature_settings_tool_notes_desc), tools.onOpenNotes, "more_notes")
                    ToolRow(Icons.Outlined.Description, stringResource(R.string.feature_settings_tool_documents), stringResource(R.string.feature_settings_tool_documents_desc), tools.onOpenDocuments, "more_documents")
                    ToolRow(Icons.Outlined.School, stringResource(R.string.feature_settings_tool_study), stringResource(R.string.feature_settings_tool_study_desc), tools.onOpenStudy, "more_study")
                    ToolRow(Icons.Outlined.Face, stringResource(R.string.feature_settings_tool_roboface), stringResource(R.string.feature_settings_tool_roboface_desc), tools.onOpenRoboFace, "more_roboface")
                    ToolRow(Icons.Outlined.Memory, stringResource(R.string.feature_settings_tool_ai_models), stringResource(R.string.feature_settings_tool_ai_models_desc), tools.onOpenAiModels, "more_ai_models")
                    ToolRow(Icons.Outlined.Psychology, stringResource(R.string.feature_settings_tool_ai_memory), stringResource(R.string.feature_settings_tool_ai_memory_desc), tools.onOpenAiMemory, "more_ai_memory")
                }
                item {
                    ToolRow(Icons.Outlined.AccountBalanceWallet, stringResource(R.string.feature_settings_tool_money), stringResource(R.string.feature_settings_tool_money_desc), tools.onOpenMoney, "more_money")
                }
                item {
                    ToolRow(Icons.Outlined.FavoriteBorder, stringResource(R.string.feature_settings_tool_lifestyle), stringResource(R.string.feature_settings_tool_lifestyle_desc), tools.onOpenLifestyle, "more_lifestyle")
                }
                item {
                    ToolRow(Icons.Outlined.Insights, stringResource(R.string.feature_settings_tool_insights), stringResource(R.string.feature_settings_tool_insights_desc), tools.onOpenInsights, "more_insights")
                }
                item {
                    ToolRow(Icons.Outlined.Timer, stringResource(R.string.feature_settings_tool_focus), stringResource(R.string.feature_settings_tool_focus_desc), tools.onOpenFocus, "more_focus")
                }
                tools.onAddWidget?.let { addWidget ->
                    item {
                        ToolRow(Icons.Outlined.Widgets, stringResource(R.string.feature_settings_tool_widget), stringResource(R.string.feature_settings_tool_widget_desc), addWidget, "more_add_widget")
                    }
                }

                item { LpSectionHeader(stringResource(R.string.feature_settings_appearance)) }
                item {
                    Setting(stringResource(R.string.feature_settings_theme)) {
                        LpSegmentedChoice(
                            options = ThemeMode.entries,
                            selected = prefs.themeMode,
                            onSelect = { choice -> onUpdate { it.copy(themeMode = choice) } },
                            label = { it.label() },
                        )
                    }
                }
                item {
                    Setting(stringResource(R.string.feature_settings_accent)) {
                        LpAccentPicker(
                            selected = prefs.accent,
                            onSelect = { choice -> onUpdate { it.copy(accent = choice) } },
                        )
                    }
                }
                if (supportsDynamicColor) {
                    item {
                        SwitchSetting(
                            title = stringResource(R.string.feature_settings_dynamic_color),
                            description = stringResource(R.string.feature_settings_dynamic_color_desc),
                            checked = prefs.dynamicColor,
                            onCheckedChange = { on -> onUpdate { it.copy(dynamicColor = on) } },
                        )
                    }
                }

                item { LpSectionHeader(stringResource(R.string.feature_settings_date_time)) }
                item {
                    Setting(stringResource(R.string.feature_settings_time_format)) {
                        LpSegmentedChoice(
                            options = TimeFormat.entries,
                            selected = prefs.timeFormat,
                            onSelect = { choice -> onUpdate { it.copy(timeFormat = choice) } },
                            label = { it.label() },
                        )
                    }
                }
                item {
                    Setting(stringResource(R.string.feature_settings_first_day)) {
                        LpSegmentedChoice(
                            options = FIRST_DAY_CHOICES,
                            selected = prefs.firstDayOfWeek,
                            onSelect = { choice -> onUpdate { it.copy(firstDayOfWeek = choice) } },
                            label = { it.getDisplayName(TextStyle.FULL, locale) },
                        )
                    }
                }

                item { LpSectionHeader(stringResource(R.string.feature_settings_your_day)) }
                item {
                    DayRhythmEditor(
                        rhythm = prefs.dayRhythm,
                        is24Hour = prefs.timeFormat.is24Hour(),
                        onChange = { rhythm -> onUpdate { it.copy(dayRhythm = rhythm) } },
                        modifier = Modifier.padding(vertical = LpSpacing.s),
                    )
                }

                item { LpSectionHeader(stringResource(R.string.feature_settings_planning)) }
                item {
                    Setting(stringResource(R.string.feature_settings_strategy)) {
                        LpSegmentedChoice(
                            options = SchedulingStrategy.entries,
                            selected = prefs.schedulingStrategy,
                            onSelect = { choice -> onUpdate { it.copy(schedulingStrategy = choice) } },
                            label = { it.label() },
                        )
                        Text(
                            prefs.schedulingStrategy.description(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    Setting(stringResource(R.string.feature_settings_default_reminder)) {
                        LpSegmentedChoice(
                            options = UserPreferences.REMINDER_CHOICES.take(5),
                            selected = prefs.defaultReminderMinutes,
                            onSelect = { choice -> onUpdate { it.copy(defaultReminderMinutes = choice) } },
                            label = { reminderLabel(it) },
                        )
                    }
                }
                item {
                    SwitchSetting(
                        title = stringResource(R.string.feature_settings_breaks),
                        description = stringResource(R.string.feature_settings_breaks_desc),
                        checked = prefs.breaksEnabled,
                        onCheckedChange = { on -> onUpdate { it.copy(breaksEnabled = on) } },
                    )
                }

                item { LpSectionHeader(stringResource(R.string.feature_settings_focus)) }
                item {
                    Setting(stringResource(R.string.feature_settings_focus_length)) {
                        MinuteChips(UserPreferences.FOCUS_CHOICES, prefs.focusMinutes) { m -> onUpdate { it.copy(focusMinutes = m) } }
                    }
                }
                item {
                    Setting(stringResource(R.string.feature_settings_break_length)) {
                        MinuteChips(UserPreferences.BREAK_CHOICES, prefs.breakMinutes) { m -> onUpdate { it.copy(breakMinutes = m) } }
                    }
                }

                item { LpSectionHeader(stringResource(R.string.feature_settings_reminders)) }
                item { ReminderSettingsRows() }

                item { LpSectionHeader(stringResource(R.string.feature_settings_security)) }
                item { securitySection() }

                item { LpSectionHeader(stringResource(R.string.feature_settings_your_data)) }
                item { dataSection() }

                item { LpSectionHeader(stringResource(R.string.feature_settings_about)) }
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.feature_settings_version)) },
                        supportingContent = { Text(appVersion) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    )
                }
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.feature_settings_privacy)) },
                        supportingContent = { Text(stringResource(R.string.feature_settings_privacy_desc)) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    )
                }
                item {
                    ToolRow(Icons.Outlined.Code, stringResource(R.string.feature_settings_notices), stringResource(R.string.feature_settings_notices_desc), tools.onOpenNotices, "more_notices")
                }
            }
        }
    }
}

@Composable
private fun ToolRow(icon: ImageVector, title: String, description: String, onClick: () -> Unit, tag: String) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        trailingContent = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickable(onClick = onClick).testTag(tag),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MinuteChips(choices: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
        choices.forEach { minutes ->
            FilterChip(selected = minutes == selected, onClick = { onSelect(minutes) }, label = { Text(durationLabel(minutes)) })
        }
    }
}

@Composable
private fun Setting(title: String, content: @Composable () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
        modifier = Modifier.fillMaxWidth().padding(vertical = LpSpacing.s),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        content()
    }
}

@Composable
private fun SwitchSetting(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        // The whole row toggles, not only the small switch.
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange).padding(horizontal = 0.dp),
    )
}

@Composable
private fun rememberAppVersion(): String {
    val context = LocalContext.current
    return remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull()
            .orEmpty()
    }
}
