package com.lifepilot.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lifepilot.core.designsystem.R
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.Task
import com.lifepilot.domain.model.TaskStatus
import java.time.LocalDate
import java.time.LocalTime

/** One task in a list: a round check button, the title and a line of details. */
@Composable
fun TaskRow(
    task: Task,
    today: LocalDate,
    now: LocalTime,
    is24Hour: Boolean,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val done = task.status == TaskStatus.COMPLETED
    val inactive = done || task.status == TaskStatus.CANCELLED
    val overdue = task.isOverdue(today, now)

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LpSpacing.m),
            modifier = Modifier.padding(horizontal = LpSpacing.m, vertical = LpSpacing.m),
        ) {
            CompletionCheck(
                checked = done,
                priority = task.priority,
                title = task.title,
                onToggle = onToggleDone,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                    color = if (inactive) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                TaskMetaLine(task, today, is24Hour, overdue)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskMetaLine(task: Task, today: LocalDate, is24Hour: Boolean, overdue: Boolean) {
    val parts = mutableListOf<@Composable () -> Unit>()
    val due = task.dueDate
    if (due != null) {
        val color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        val text = dueLabel(due, task.dueTime, today, is24Hour)
        parts += { Meta(Icons.Outlined.Schedule, text, color) }
    }
    if (task.recurrence != null) {
        val text = stringResource(R.string.core_designsystem_repeats)
        parts += { Meta(Icons.Outlined.Repeat, null, MaterialTheme.colorScheme.onSurfaceVariant, text) }
    }
    if (task.subtasks.isNotEmpty()) {
        val text = "${task.subtasks.count { it.isDone }}/${task.subtasks.size}"
        parts += { Meta(Icons.Outlined.Checklist, text, MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (task.priority == Priority.URGENT || task.priority == Priority.HIGH) {
        val label = task.priority.label()
        val color = task.priority.color()
        parts += { Text(label, style = MaterialTheme.typography.labelMedium, color = color) }
    }
    task.category?.let { category ->
        parts += {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier
                        .size(8.dp)
                        .background(category.colorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.outline, CircleShape),
                )
                Text(
                    category.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    if (parts.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(LpSpacing.m),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        parts.forEach { it() }
    }
}

@Composable
private fun Meta(icon: ImageVector, text: String?, color: Color, description: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            icon,
            contentDescription = description,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        if (text != null) {
            Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
        }
    }
}

/** Round check button. Its ring uses the priority colour, so urgency shows at a glance. */
@Composable
fun CompletionCheck(
    checked: Boolean,
    priority: Priority,
    title: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ring = priority.color()
    val fill by animateColorAsState(if (checked) ring else Color.Transparent, label = "check-fill")
    val description = stringResource(
        if (checked) R.string.core_designsystem_mark_not_done else R.string.core_designsystem_mark_done,
        title,
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(40.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = description },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(24.dp)
                .background(fill, CircleShape)
                .border(2.dp, ring, CircleShape),
        ) {
            if (checked) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
