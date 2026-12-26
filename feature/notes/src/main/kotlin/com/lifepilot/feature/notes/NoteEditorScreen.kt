package com.lifepilot.feature.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatLongDate
import com.lifepilot.domain.model.NoteDraftError
import java.time.ZoneId

@Composable
fun NoteEditorScreen(onClose: () -> Unit, viewModel: NoteEditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.closed.collect { onClose() } }
    NoteEditorContent(
        state = state,
        options = options,
        onEdit = viewModel::edit,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onClose = onClose,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditorContent(
    state: NoteEditorUiState,
    options: NoteLinkOptions,
    onEdit: ((NoteEditorDraft) -> NoteEditorDraft) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showMenu by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var pickTask by rememberSaveable { mutableStateOf(false) }
    val tryClose = { if (state.hasChanges) showDiscard = true else onClose() }
    BackHandler(enabled = state.hasChanges) { showDiscard = true }
    val draft = state.draft
    val errors = state.errors
    val bodyFocus = remember { FocusRequester() }
    // A new note opens with the keyboard ready.
    LaunchedEffect(state.loading) {
        if (!state.loading && state.isNew && draft.body.isEmpty()) runCatching { bodyFocus.requestFocus() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = tryClose) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_notes_close))
                    }
                },
                title = { Text(stringResource(if (state.isNew) R.string.feature_notes_new else R.string.feature_notes_edit)) },
                actions = {
                    if (!state.loading && !state.missing) {
                        IconToggleButton(
                            checked = draft.pinned,
                            onCheckedChange = { pinned -> onEdit { it.copy(pinned = pinned) } },
                            modifier = Modifier.testTag("note_pin"),
                        ) {
                            Icon(
                                Icons.Outlined.PushPin,
                                contentDescription = stringResource(if (draft.pinned) R.string.feature_notes_unpin else R.string.feature_notes_pin),
                                tint = if (draft.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    TextButton(
                        onClick = onSave,
                        enabled = !state.loading && !state.saving && !state.missing,
                        modifier = Modifier.testTag("note_save"),
                    ) { Text(stringResource(R.string.feature_notes_save)) }
                    if (!state.isNew && !state.missing) {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.feature_notes_more))
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.feature_notes_delete)) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                                    onClick = { showMenu = false; confirmDelete = true },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                state.missing -> Text(stringResource(R.string.feature_notes_missing), Modifier.padding(LpSpacing.xl))
                else -> Column(
                    verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(horizontal = LpSpacing.l, vertical = LpSpacing.s),
                ) {
                    TextField(
                        value = draft.title,
                        onValueChange = { text -> onEdit { it.copy(title = text) } },
                        placeholder = { Text(stringResource(R.string.feature_notes_title_hint), style = MaterialTheme.typography.titleLarge) },
                        textStyle = MaterialTheme.typography.titleLarge,
                        singleLine = true,
                        isError = NoteDraftError.TITLE_TOO_LONG in errors,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = plainFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("note_title_field"),
                    )
                    TextField(
                        value = draft.body,
                        onValueChange = { text -> onEdit { it.copy(body = text) } },
                        placeholder = { Text(stringResource(R.string.feature_notes_body_hint)) },
                        isError = NoteDraftError.EMPTY in errors || NoteDraftError.BODY_TOO_LONG in errors,
                        supportingText = when {
                            NoteDraftError.EMPTY in errors -> { { Text(stringResource(R.string.feature_notes_error_empty)) } }
                            NoteDraftError.BODY_TOO_LONG in errors -> { { Text(stringResource(R.string.feature_notes_error_too_long)) } }
                            else -> null
                        },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = plainFieldColors(),
                        minLines = 6,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp).focusRequester(bodyFocus).testTag("note_body_field"),
                    )
                    state.updatedAt?.let {
                        Text(
                            stringResource(R.string.feature_notes_edited, formatLongDate(it.atZone(ZoneId.systemDefault()).toLocalDate(), currentLocale())),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(Modifier.padding(vertical = LpSpacing.s))

                    if (options.categories.isNotEmpty()) {
                        FieldTitle(stringResource(R.string.feature_notes_category))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                            FilterChip(
                                selected = draft.categoryId == null,
                                onClick = { onEdit { it.copy(categoryId = null) } },
                                label = { Text(stringResource(R.string.feature_notes_none)) },
                            )
                            options.categories.forEach { category ->
                                FilterChip(
                                    selected = draft.categoryId == category.id,
                                    onClick = { onEdit { it.copy(categoryId = category.id) } },
                                    label = { Text(category.name) },
                                )
                            }
                        }
                    }
                    if (options.projects.isNotEmpty()) {
                        FieldTitle(stringResource(R.string.feature_notes_project))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                            FilterChip(
                                selected = draft.projectId == null,
                                onClick = { onEdit { it.copy(projectId = null) } },
                                label = { Text(stringResource(R.string.feature_notes_none)) },
                            )
                            options.projects.forEach { project ->
                                FilterChip(
                                    selected = draft.projectId == project.id,
                                    onClick = { onEdit { it.copy(projectId = project.id) } },
                                    label = { Text(project.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.testTag("note_project_${project.id}"),
                                )
                            }
                        }
                    }
                    FieldTitle(stringResource(R.string.feature_notes_task))
                    val linkedTask = options.tasks.firstOrNull { it.id == draft.taskId }
                    if (draft.taskId == null || linkedTask == null) {
                        AssistChip(
                            onClick = { pickTask = true },
                            leadingIcon = { Icon(Icons.Outlined.Link, null) },
                            label = { Text(stringResource(R.string.feature_notes_pick_task)) },
                            modifier = Modifier.testTag("note_pick_task"),
                        )
                    } else {
                        InputChip(
                            selected = true,
                            onClick = { pickTask = true },
                            label = { Text(linkedTask.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = {
                                IconButton(onClick = { onEdit { it.copy(taskId = null) } }) {
                                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_notes_remove_link))
                                }
                            },
                            modifier = Modifier.testTag("note_linked_task"),
                        )
                    }
                    Box(Modifier.padding(bottom = LpSpacing.xxl))
                }
            }
        }
    }

    if (pickTask) {
        AlertDialog(
            onDismissRequest = { pickTask = false },
            title = { Text(stringResource(R.string.feature_notes_pick_task)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(options.tasks, key = { it.id }) { task ->
                        ListItem(
                            headlineContent = { Text(task.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onEdit { it.copy(taskId = task.id) }
                                    pickTask = false
                                }
                                .testTag("note_task_option_${task.id}"),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickTask = false }) { Text(stringResource(R.string.feature_notes_cancel)) } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.feature_notes_delete_title)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }, modifier = Modifier.testTag("note_confirm_delete")) {
                    Text(stringResource(R.string.feature_notes_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.feature_notes_cancel)) } },
        )
    }

    if (showDiscard) {
        AlertDialog(
            onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.feature_notes_discard_title)) },
            confirmButton = { TextButton(onClick = { showDiscard = false; onClose() }) { Text(stringResource(R.string.feature_notes_discard)) } },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.feature_notes_keep_editing)) } },
        )
    }
}

@Composable
private fun FieldTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = LpSpacing.m),
    )
}

@Composable
private fun plainFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    errorContainerColor = Color.Transparent,
)
