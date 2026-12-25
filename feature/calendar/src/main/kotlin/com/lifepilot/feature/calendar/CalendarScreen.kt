package com.lifepilot.feature.calendar

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.res.stringResource
import com.lifepilot.core.designsystem.component.LpEmptyState

/** Not built yet: this screen says so plainly instead of pretending. See DEVELOPMENT_STATUS.md. */
@Composable
fun CalendarScreen(modifier: Modifier = Modifier) {
    LpEmptyState(
        icon = Icons.Outlined.CalendarMonth,
        title = stringResource(R.string.feature_calendar_title),
        message = stringResource(R.string.feature_calendar_coming),
        modifier = modifier.windowInsetsPadding(WindowInsets.statusBars),
    )
}
