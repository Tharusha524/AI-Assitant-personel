package com.lifepilot.feature.documents

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.automirrored.outlined.ShortText
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.domain.knowledge.DocumentLimits

@Composable
fun DocumentDetailScreen(
    onBack: () -> Unit,
    onTool: (documentId: Long, DocumentTool) -> Unit,
    onStudy: (documentId: Long) -> Unit,
    viewModel: DocumentDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.deleted) { if (state.deleted) onBack() }
    DocumentDetailContent(
        state,
        onBack,
        onRename = viewModel::rename,
        onDelete = viewModel::delete,
        onTool = { tool -> state.document?.let { onTool(it.id, tool) } },
        onStudy = { state.document?.let { onStudy(it.id) } },
    )
}

private enum class DetailDialog { RENAME, DELETE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailContent(
    state: DocumentDetailState,
    onBack: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onTool: (DocumentTool) -> Unit = {},
    onStudy: () -> Unit = {},
) {
    var dialog by rememberSaveable { mutableStateOf<DetailDialog?>(null) }
    var aiMenu by rememberSaveable { mutableStateOf(false) }
    val doc = state.document
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_documents_back))
                    }
                },
                title = { Text(doc?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    if (doc != null) {
                        Box {
                            IconButton(onClick = { aiMenu = true }, modifier = Modifier.testTag("document_ai")) {
                                Icon(Icons.Outlined.AutoAwesome, stringResource(R.string.feature_documents_ai_tools))
                            }
                            DropdownMenu(expanded = aiMenu, onDismissRequest = { aiMenu = false }) {
                                listOf(
                                    Triple(DocumentTool.SUMMARY, Icons.AutoMirrored.Outlined.ShortText, "document_ai_summary"),
                                    Triple(DocumentTool.NOTES, Icons.Outlined.School, "document_ai_notes"),
                                    Triple(DocumentTool.ASK, Icons.Outlined.QuestionAnswer, "document_ai_ask"),
                                ).forEach { (tool, icon, tag) ->
                                    DropdownMenuItem(
                                        text = { Text(toolName(tool)) },
                                        leadingIcon = { Icon(icon, null) },
                                        onClick = { aiMenu = false; onTool(tool) },
                                        modifier = Modifier.testTag(tag),
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.feature_documents_ai_study)) },
                                    leadingIcon = { Icon(Icons.Outlined.Quiz, null) },
                                    onClick = { aiMenu = false; onStudy() },
                                    modifier = Modifier.testTag("document_ai_study"),
                                )
                            }
                        }
                        IconButton(onClick = { dialog = DetailDialog.RENAME }, modifier = Modifier.testTag("document_rename")) {
                            Icon(Icons.Outlined.Edit, stringResource(R.string.feature_documents_rename))
                        }
                        IconButton(onClick = { dialog = DetailDialog.DELETE }, modifier = Modifier.testTag("document_delete")) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.feature_documents_delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val parts = state.parts
            when {
                parts == null -> CircularProgressIndicator(Modifier.padding(LpSpacing.xxl))
                doc == null -> Text(stringResource(R.string.feature_documents_gone), modifier = Modifier.padding(LpSpacing.l))
                else -> {
                    val listState = rememberLazyListState()
                    // Item 0 is the info line, so chunk n is item n + 1.
                    LaunchedEffect(state.focusChunk, parts.size) {
                        state.focusChunk?.takeIf { it < parts.size }?.let { listState.scrollToItem(it + 1) }
                    }
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = LpSpacing.l, end = LpSpacing.l, bottom = LpSpacing.xxl),
                        verticalArrangement = Arrangement.spacedBy(LpSpacing.xs),
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().testTag("document_text"),
                    ) {
                        item {
                            Text(
                                documentInfo(doc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = LpSpacing.s),
                            )
                        }
                        itemsIndexed(parts, key = { _, p -> p.chunk.id }) { i, part ->
                            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                                val page = part.chunk.page
                                if (page != null && page != parts.getOrNull(i - 1)?.chunk?.page) {
                                    Text(
                                        stringResource(R.string.feature_documents_page, page),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = LpSpacing.m),
                                    )
                                }
                                val focused = state.focusChunk == part.chunk.index
                                SelectionContainer {
                                    Text(
                                        part.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (focused) Modifier.background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.small) else Modifier)
                                            .padding(if (focused) LpSpacing.s else 0.dp)
                                            .testTag("chunk_${part.chunk.index}"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    when (dialog) {
        DetailDialog.RENAME -> RenameDialog(doc?.title.orEmpty(), onDismiss = { dialog = null }) { dialog = null; onRename(it) }
        DetailDialog.DELETE -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.feature_documents_delete_title)) },
            text = { Text(stringResource(R.string.feature_documents_delete_text)) },
            confirmButton = {
                TextButton(onClick = { dialog = null; onDelete() }, modifier = Modifier.testTag("document_delete_confirm")) {
                    Text(stringResource(R.string.feature_documents_delete))
                }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.feature_documents_cancel)) } },
        )
        null -> Unit
    }
}

@Composable
private fun RenameDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_documents_rename)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(DocumentLimits.MAX_TITLE) },
                label = { Text(stringResource(R.string.feature_documents_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("document_name"),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank(), modifier = Modifier.testTag("document_name_save")) {
                Text(stringResource(R.string.feature_documents_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_documents_cancel)) } },
    )
}
