package com.lifepilot.feature.tasks

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.res.stringResource
import com.lifepilot.core.designsystem.component.LpEmptyState

/** Not built yet: this screen says so plainly instead of pretending. See DEVELOPMENT_STATUS.md. */
@Composable
fun TasksScreen(modifier: Modifier = Modifier) {
    LpEmptyState(
        icon = Icons.Outlined.TaskAlt,
        title = stringResource(R.string.feature_tasks_title),
        message = stringResource(R.string.feature_tasks_coming),
        modifier = modifier.windowInsetsPadding(WindowInsets.statusBars),
    )
}
