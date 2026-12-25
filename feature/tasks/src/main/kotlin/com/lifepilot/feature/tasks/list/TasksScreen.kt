package com.lifepilot.feature.tasks.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpEmptyState
import com.lifepilot.core.designsystem.component.TaskRow
import com.lifepilot.core.designsystem.component.label
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.domain.model.Priority
import com.lifepilot.domain.model.TaskSort
import com.lifepilot.domain.model.TaskView
import com.lifepilot.feature.tasks.R
import com.lifepilot.feature.tasks.categories.ManageCategoriesDialog
import com.lifepilot.feature.tasks.categories.NewCategoryDialog
import com.lifepilot.feature.tasks.editor.ColorDot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    onOpenTask: (Long) -> Unit,
    onAddTask: () -> Unit,
    viewModel: TasksViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val completedText = stringResource(R.string.feature_tasks_completed_snack)
    val undoText = stringResource(R.string.feature_tasks_undo)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshClock() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TasksEvent.Completed -> {
                    val result = snackbar.showSnackbar(
                        message = completedText.format(event.title),
                        actionLabel = undoText,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoComplete(event.result)
                }
            }
        }
    }

    var showSortMenu by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showCategories by rememberSaveable { mutableStateOf(false) }
    var showNewCategory by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_tasks_title)) },
                actions = {
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Outlined.Sort, stringResource(R.string.feature_tasks_sort))
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            TaskSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = { Text(sort.label()) },
                                    leadingIcon = {
                                        if (state?.filter?.sort == sort) Icon(Icons.Outlined.Check, null) else Box(Modifier.size(24.dp))
                                    },
                                    onClick = { viewModel.setSort(sort); showSortMenu = false },
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Outlined.MoreVert, stringResource(R.string.feature_tasks_more_actions))
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.feature_tasks_manage_categories)) },
                                onClick = { showOverflow = false; showCategories = true },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddTask,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text(stringResource(R.string.feature_tasks_new_task)) },
                modifier = Modifier.testTag("tasks_add"),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val s = state ?: return@Scaffold
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                OutlinedTextField(
                    value = s.filter.query,
                    onValueChange = viewModel::setQuery,
                    placeholder = { Text(stringResource(R.string.feature_tasks_search)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        if (s.filter.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setQuery("") }) {
                                Icon(Icons.Outlined.Close, stringResource(R.string.feature_tasks_clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.l),
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(LpSpacing.s),
                    contentPadding = PaddingValues(horizontal = LpSpacing.l, vertical = LpSpacing.s),
                ) {
                    item {
                        FilterChip(
                            selected = s.filter.hasExtraFilters,
                            onClick = { showFilters = true },
                            leadingIcon = {
                                BadgedBox(badge = { if (s.filter.hasExtraFilters) Badge() }) {
                                    Icon(Icons.Outlined.FilterList, null, Modifier.size(18.dp))
                                }
                            },
                            label = { Text(stringResource(R.string.feature_tasks_filters)) },
                        )
                    }
                    items(TaskView.entries) { view ->
                        FilterChip(
                            selected = s.filter.view == view,
                            onClick = { viewModel.setView(view) },
                            label = { Text(view.label()) },
                        )
                    }
                }

                if (s.tasks.isEmpty()) {
                    LpEmptyState(
                        icon = Icons.Outlined.TaskAlt,
                        title = stringResource(
                            if (s.hasAnyTasks) R.string.feature_tasks_empty_filtered_title else R.string.feature_tasks_empty_title,
                        ),
                        message = stringResource(
                            if (s.hasAnyTasks) R.string.feature_tasks_empty_filtered_body else R.string.feature_tasks_empty_body,
                        ),
                    )
                } else {
                    val is24 = s.timeFormat.is24Hour()
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                        contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, bottom = 96.dp),
                        modifier = Modifier.testTag("tasks_list"),
                    ) {
                        items(s.tasks, key = { it.id }) { task ->
                            TaskRow(
                                task = task,
                                today = s.today,
                                now = s.now,
                                is24Hour = is24,
                                onToggleDone = { viewModel.toggleDone(task) },
                                onClick = { onOpenTask(task.id) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }

        if (showFilters) {
            ModalBottomSheet(onDismissRequest = { showFilters = false }) {
                FilterSheet(
                    state = s,
                    onTogglePriority = viewModel::togglePriority,
                    onCategory = viewModel::setCategory,
                    onTag = viewModel::setTag,
                    onClear = viewModel::clearExtraFilters,
                )
            }
        }
        if (showCategories) {
            ManageCategoriesDialog(
                categories = s.categories,
                onDelete = viewModel::deleteCategory,
                onAdd = { showNewCategory = true },
                onDismiss = { showCategories = false },
            )
        }
        if (showNewCategory) {
            NewCategoryDialog(
                onDismiss = { showNewCategory = false },
                onCreate = { name, color -> viewModel.createCategory(name, color); showNewCategory = false },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    state: TasksUiState,
    onTogglePriority: (Priority) -> Unit,
    onCategory: (Long?) -> Unit,
    onTag: (String?) -> Unit,
    onClear: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
        modifier = Modifier.padding(horizontal = LpSpacing.xl).padding(bottom = LpSpacing.xxl),
    ) {
        Text(stringResource(R.string.feature_tasks_priority), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            Priority.entries.forEach { p ->
                FilterChip(selected = p in state.filter.priorities, onClick = { onTogglePriority(p) }, label = { Text(p.label()) })
            }
        }
        if (state.categories.isNotEmpty()) {
            Text(stringResource(R.string.feature_tasks_category), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                state.categories.forEach { c ->
                    FilterChip(
                        selected = state.filter.categoryId == c.id,
                        onClick = { onCategory(if (state.filter.categoryId == c.id) null else c.id) },
                        leadingIcon = { ColorDot(c.colorArgb) },
                        label = { Text(c.name) },
                    )
                }
            }
        }
        if (state.tags.isNotEmpty()) {
            Text(stringResource(R.string.feature_tasks_tags), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                state.tags.forEach { tag ->
                    val selected = state.filter.tag.equals(tag, ignoreCase = true)
                    FilterChip(selected = selected, onClick = { onTag(if (selected) null else tag) }, label = { Text(tag) })
                }
            }
        }
        TextButton(onClick = onClear, enabled = state.filter.hasExtraFilters) {
            Text(stringResource(R.string.feature_tasks_clear_filters))
        }
    }
}

@Composable
private fun TaskView.label(): String = stringResource(
    when (this) {
        TaskView.OPEN -> R.string.feature_tasks_view_open
        TaskView.TODAY -> R.string.feature_tasks_view_today
        TaskView.UPCOMING -> R.string.feature_tasks_view_upcoming
        TaskView.COMPLETED -> R.string.feature_tasks_view_completed
        TaskView.ALL -> R.string.feature_tasks_view_all
    },
)

@Composable
private fun TaskSort.label(): String = stringResource(
    when (this) {
        TaskSort.DUE_DATE -> R.string.feature_tasks_sort_due
        TaskSort.PRIORITY -> R.string.feature_tasks_sort_priority
        TaskSort.CREATED -> R.string.feature_tasks_sort_created
        TaskSort.TITLE -> R.string.feature_tasks_sort_title
    },
)
