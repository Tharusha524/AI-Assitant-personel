package com.lifepilot.feature.tasks.categories

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.domain.model.Category
import com.lifepilot.feature.tasks.R
import com.lifepilot.feature.tasks.editor.ColorDot

private const val MAX_NAME = 40

internal val CATEGORY_COLORS = listOf(
    0xFF3557D6, 0xFF006A6A, 0xFF6750A4, 0xFFA43F2A,
    0xFF2E6B3F, 0xFF8A5100, 0xFFB0336B, 0xFF5A5D72,
).map { it.toInt() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewCategoryDialog(onDismiss: () -> Unit, onCreate: (String, Int?) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(CATEGORY_COLORS.first()) }
    val valid = name.isNotBlank() && name.trim().length <= MAX_NAME

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_tasks_new_category)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.l)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= MAX_NAME) name = it },
                    label = { Text(stringResource(R.string.feature_tasks_category_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s), verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                    CATEGORY_COLORS.forEach { option ->
                        val selected = option == color
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .border(if (selected) 3.dp else 0.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                                .selectable(selected = selected, role = Role.RadioButton, onClick = { color = option }),
                        ) {
                            Surface(shape = CircleShape, color = Color(option), modifier = Modifier.size(30.dp)) {}
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name.trim(), color) }, enabled = valid) {
                Text(stringResource(R.string.feature_tasks_create))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_tasks_cancel)) } },
    )
}

/** Lists categories with delete buttons. Deleting keeps the tasks; they just lose the category. */
@Composable
fun ManageCategoriesDialog(
    categories: List<Category>,
    onDelete: (Category) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pendingDelete by rememberSaveable { mutableStateOf<Long?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_tasks_categories)) },
        text = {
            Column {
                if (categories.isEmpty()) {
                    Text(stringResource(R.string.feature_tasks_no_categories), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                categories.forEach { category ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.m)) {
                        ColorDot(category.colorArgb)
                        Text(category.name, modifier = Modifier.weight(1f))
                        IconButton(onClick = { pendingDelete = category.id }) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.feature_tasks_delete_category, category.name))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onAdd) { Text(stringResource(R.string.feature_tasks_new_category)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_tasks_done)) } },
    )
    val target = categories.firstOrNull { it.id == pendingDelete }
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.feature_tasks_delete_category, target.name)) },
            text = { Text(stringResource(R.string.feature_tasks_delete_category_body)) },
            confirmButton = {
                TextButton(onClick = { onDelete(target); pendingDelete = null }) {
                    Text(stringResource(R.string.feature_tasks_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.feature_tasks_cancel)) } },
        )
    }
}
