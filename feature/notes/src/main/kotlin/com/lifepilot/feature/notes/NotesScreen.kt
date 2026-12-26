package com.lifepilot.feature.notes

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.component.LpEmptyState
import com.lifepilot.core.designsystem.theme.LpSpacing

@Composable
fun NotesScreen(
    onBack: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onNewNote: () -> Unit,
    viewModel: NotesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NotesContent(
        state = state,
        onBack = onBack,
        onOpenNote = onOpenNote,
        onNewNote = onNewNote,
        onQuery = viewModel::setQuery,
        onCategory = viewModel::setCategory,
        onTogglePin = { viewModel.setPinned(it.id, !it.pinned) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesContent(
    state: NotesUiState?,
    onBack: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onNewNote: () -> Unit,
    onQuery: (String) -> Unit,
    onCategory: (Long?) -> Unit,
    onTogglePin: (com.lifepilot.domain.model.Note) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_notes_back))
                    }
                },
                title = { Text(stringResource(R.string.feature_notes_title)) },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewNote,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text(stringResource(R.string.feature_notes_new)) },
                modifier = Modifier.testTag("notes_add"),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when {
                state == null -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                state.totalNotes == 0 -> LpEmptyState(
                    icon = Icons.AutoMirrored.Outlined.StickyNote2,
                    title = stringResource(R.string.feature_notes_empty_title),
                    message = stringResource(R.string.feature_notes_empty_body),
                )
                else -> Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQuery,
                        placeholder = { Text(stringResource(R.string.feature_notes_search)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { onQuery("") }) {
                                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_notes_clear_search))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.l).testTag("notes_search"),
                    )
                    if (state.categories.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(LpSpacing.s),
                            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = LpSpacing.l, vertical = LpSpacing.xs),
                        ) {
                            FilterChip(selected = state.categoryId == null, onClick = { onCategory(null) }, label = { Text(stringResource(R.string.feature_notes_all)) })
                            state.categories.forEach { category ->
                                FilterChip(
                                    selected = state.categoryId == category.id,
                                    onClick = { onCategory(if (state.categoryId == category.id) null else category.id) },
                                    label = { Text(category.name) },
                                )
                            }
                        }
                    }
                    if (state.notes.isEmpty()) {
                        Text(stringResource(R.string.feature_notes_no_results), Modifier.padding(LpSpacing.l))
                    }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
                        contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, top = LpSpacing.s, bottom = 96.dp),
                    ) {
                        items(state.notes, key = { it.note.id }) { item ->
                            NoteCard(item, onClick = { onOpenNote(item.note.id) }, onTogglePin = { onTogglePin(item.note) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteCard(item: NoteItem, onClick: () -> Unit, onTogglePin: () -> Unit) {
    val note = item.note
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().testTag("note_${note.id}"),
    ) {
        Row(Modifier.padding(start = LpSpacing.l, top = LpSpacing.m, bottom = LpSpacing.m)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                Text(note.displayTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val preview = notePreview(note)
                if (preview.isNotEmpty()) {
                    Text(
                        preview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val links = listOfNotNull(note.category?.name, item.projectName, item.taskTitle)
                if (links.isNotEmpty()) {
                    Text(
                        links.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onTogglePin) {
                Icon(
                    Icons.Outlined.PushPin,
                    contentDescription = stringResource(if (note.pinned) R.string.feature_notes_unpin else R.string.feature_notes_pin),
                    tint = if (note.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** The text under the title: the body, without the line already used as the title. */
internal fun notePreview(note: com.lifepilot.domain.model.Note): String {
    val lines = note.body.lines().map { it.trim() }.filter { it.isNotEmpty() }
    return (if (note.title.isBlank()) lines.drop(1) else lines).joinToString(" ")
}
