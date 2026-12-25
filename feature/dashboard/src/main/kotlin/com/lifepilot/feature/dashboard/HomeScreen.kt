package com.lifepilot.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatLongDate
import com.lifepilot.core.designsystem.util.formatTime
import com.lifepilot.core.designsystem.util.is24Hour

@Composable
fun HomeScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshClock() }
    state?.let { HomeContent(it) }
}

@Composable
fun HomeContent(state: HomeUiState, modifier: Modifier = Modifier) {
    val locale = currentLocale()
    val is24 = state.timeFormat.is24Hour()
    fun time(t: java.time.LocalTime) = formatTime(t, is24, locale)

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(LpSpacing.l),
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = LpSpacing.l),
        ) {
            item {
                Column(Modifier.padding(top = LpSpacing.xl, bottom = LpSpacing.s)) {
                    Text(
                        formatLongDate(state.today, locale),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        stringResource(state.greeting.textRes()),
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(LpSpacing.m),
                        modifier = Modifier.padding(LpSpacing.xl),
                    ) {
                        Text(
                            stringResource(R.string.feature_dashboard_your_day),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        RhythmRow(
                            Icons.Outlined.WbSunny,
                            stringResource(R.string.feature_dashboard_wake_up),
                            time(state.rhythm.wakeTime),
                        )
                        RhythmRow(
                            Icons.Outlined.WorkOutline,
                            stringResource(R.string.feature_dashboard_work),
                            stringResource(
                                R.string.feature_dashboard_range,
                                time(state.rhythm.workStart),
                                time(state.rhythm.workEnd),
                            ),
                        )
                        RhythmRow(
                            Icons.Outlined.Bedtime,
                            stringResource(R.string.feature_dashboard_sleep),
                            time(state.rhythm.sleepTime),
                        )
                        Text(
                            stringResource(
                                R.string.feature_dashboard_awake_summary,
                                hoursText(state.rhythm.awakeMinutes),
                                hoursText(state.rhythm.workMinutes),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(LpSpacing.l),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(LpSpacing.xl),
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.EventNote, contentDescription = null)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.feature_dashboard_nothing_planned),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                stringResource(R.string.feature_dashboard_nothing_planned_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RhythmRow(icon: ImageVector, label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(LpSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun hoursText(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    return if (rest == 0) {
        stringResource(R.string.feature_dashboard_hours, hours)
    } else {
        stringResource(R.string.feature_dashboard_hours_minutes, hours, rest)
    }
}

private fun Greeting.textRes(): Int = when (this) {
    Greeting.MORNING -> R.string.feature_dashboard_good_morning
    Greeting.AFTERNOON -> R.string.feature_dashboard_good_afternoon
    Greeting.EVENING -> R.string.feature_dashboard_good_evening
    Greeting.NIGHT -> R.string.feature_dashboard_good_night
}
