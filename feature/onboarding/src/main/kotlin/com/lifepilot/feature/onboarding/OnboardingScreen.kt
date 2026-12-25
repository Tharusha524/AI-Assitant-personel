package com.lifepilot.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoneyOff
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.DayRhythmEditor
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.component.description
import com.lifepilot.core.designsystem.component.label
import com.lifepilot.core.designsystem.component.reminderLabel
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.domain.model.SchedulingStrategy
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.model.UserPreferences
import java.time.DayOfWeek
import java.time.format.TextStyle

@Composable
fun OnboardingScreen(viewModel: OnboardingViewModel = hiltViewModel()) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    OnboardingContent(
        draft = draft,
        onEdit = viewModel::edit,
        onFinish = viewModel::finish,
        onSkip = viewModel::skip,
    )
}

internal const val STEP_COUNT = 4

@Composable
fun OnboardingContent(
    draft: UserPreferences,
    onEdit: ((UserPreferences) -> UserPreferences) -> Unit,
    onFinish: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val isLast = step == STEP_COUNT - 1

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.safeDrawingPadding()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.s, vertical = LpSpacing.xs),
            ) {
                StepDots(step = step, modifier = Modifier.padding(start = LpSpacing.l).weight(1f))
                TextButton(onClick = onSkip, modifier = Modifier.testTag("onboarding_skip")) {
                    Text(stringResource(R.string.feature_onboarding_skip))
                }
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                        (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
                },
                label = "onboarding-step",
                modifier = Modifier.weight(1f),
            ) { current ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(LpSpacing.l),
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = LpSpacing.xl, vertical = LpSpacing.l),
                    ) {
                        when (current) {
                            0 -> WelcomeStep()
                            1 -> TimeStep(draft, onEdit)
                            2 -> DayStep(draft, onEdit)
                            else -> PlanningStep(draft, onEdit)
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(LpSpacing.l),
            ) {
                if (step > 0) {
                    TextButton(onClick = { step-- }) { Text(stringResource(R.string.feature_onboarding_back)) }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { if (isLast) onFinish() else step++ },
                    modifier = Modifier.testTag("onboarding_next"),
                ) {
                    Text(
                        stringResource(
                            when {
                                step == 0 -> R.string.feature_onboarding_get_started
                                isLast -> R.string.feature_onboarding_finish
                                else -> R.string.feature_onboarding_next
                            },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepDots(step: Int, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.feature_onboarding_step_of, step + 1, STEP_COUNT)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.semantics { contentDescription = description },
    ) {
        repeat(STEP_COUNT) { index ->
            val active = index == step
            Box(
                Modifier
                    .height(8.dp)
                    .width(if (active) 24.dp else 8.dp)
                    .background(
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                    ),
            )
        }
    }
}

@Composable
private fun StepTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = LpSpacing.s))
}

@Composable
private fun WelcomeStep() {
    Spacer(Modifier.height(LpSpacing.xl))
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(84.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.Navigation,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(44.dp),
            )
        }
    }
    StepTitle(
        title = stringResource(R.string.feature_onboarding_welcome_title),
        subtitle = stringResource(R.string.feature_onboarding_welcome_subtitle),
    )
    Promise(Icons.Outlined.Lock, R.string.feature_onboarding_promise_private)
    Promise(Icons.Outlined.WifiOff, R.string.feature_onboarding_promise_offline)
    Promise(Icons.Outlined.MoneyOff, R.string.feature_onboarding_promise_free)
}

@Composable
private fun Promise(icon: ImageVector, textRes: Int) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(stringResource(textRes), style = MaterialTheme.typography.bodyLarge) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

@Composable
private fun TimeStep(draft: UserPreferences, onEdit: ((UserPreferences) -> UserPreferences) -> Unit) {
    StepTitle(
        title = stringResource(R.string.feature_onboarding_time_title),
        subtitle = stringResource(R.string.feature_onboarding_time_subtitle),
    )
    FieldLabel(stringResource(R.string.feature_onboarding_language))
    Text(
        stringResource(R.string.feature_onboarding_language_value),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FieldLabel(stringResource(R.string.feature_onboarding_time_format))
    LpSegmentedChoice(
        options = TimeFormat.entries,
        selected = draft.timeFormat,
        onSelect = { choice -> onEdit { it.copy(timeFormat = choice) } },
        label = { it.label() },
    )
    FieldLabel(stringResource(R.string.feature_onboarding_first_day))
    val locale = currentLocale()
    LpSegmentedChoice(
        options = FIRST_DAY_CHOICES,
        selected = draft.firstDayOfWeek,
        onSelect = { choice -> onEdit { it.copy(firstDayOfWeek = choice) } },
        label = { it.getDisplayName(TextStyle.FULL, locale) },
    )
}

@Composable
private fun DayStep(draft: UserPreferences, onEdit: ((UserPreferences) -> UserPreferences) -> Unit) {
    StepTitle(
        title = stringResource(R.string.feature_onboarding_day_title),
        subtitle = stringResource(R.string.feature_onboarding_day_subtitle),
    )
    DayRhythmEditor(
        rhythm = draft.dayRhythm,
        is24Hour = draft.timeFormat.is24Hour(),
        onChange = { rhythm -> onEdit { it.copy(dayRhythm = rhythm) } },
    )
}

@Composable
private fun PlanningStep(draft: UserPreferences, onEdit: ((UserPreferences) -> UserPreferences) -> Unit) {
    StepTitle(
        title = stringResource(R.string.feature_onboarding_planning_title),
        subtitle = stringResource(R.string.feature_onboarding_planning_subtitle),
    )
    FieldLabel(stringResource(R.string.feature_onboarding_strategy))
    LpSegmentedChoice(
        options = SchedulingStrategy.entries,
        selected = draft.schedulingStrategy,
        onSelect = { choice -> onEdit { it.copy(schedulingStrategy = choice) } },
        label = { it.label() },
    )
    Text(
        draft.schedulingStrategy.description(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FieldLabel(stringResource(R.string.feature_onboarding_default_reminder))
    LpSegmentedChoice(
        options = UserPreferences.REMINDER_CHOICES.take(5),
        selected = draft.defaultReminderMinutes,
        onSelect = { choice -> onEdit { it.copy(defaultReminderMinutes = choice) } },
        label = { reminderLabel(it) },
    )
    ListItem(
        headlineContent = { Text(stringResource(R.string.feature_onboarding_breaks)) },
        supportingContent = { Text(stringResource(R.string.feature_onboarding_breaks_desc)) },
        trailingContent = {
            Switch(
                checked = draft.breaksEnabled,
                onCheckedChange = { on -> onEdit { it.copy(breaksEnabled = on) } },
            )
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
    )
    Text(
        stringResource(R.string.feature_onboarding_change_later),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

internal val FIRST_DAY_CHOICES = listOf(DayOfWeek.MONDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
