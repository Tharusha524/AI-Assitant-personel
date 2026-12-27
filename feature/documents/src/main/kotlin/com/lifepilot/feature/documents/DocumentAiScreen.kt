package com.lifepilot.feature.documents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.agent.knowledge.HelperError
import com.lifepilot.agent.knowledge.SourceRef
import com.lifepilot.agent.knowledge.plainText
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.domain.ai.EngineState

@Composable
fun DocumentAiScreen(
    onBack: () -> Unit,
    onOpenSource: (documentId: Long, chunk: Int) -> Unit,
    onOpenModels: () -> Unit,
    viewModel: DocumentAiViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DocumentAiContent(
        state = state,
        onBack = onBack,
        onAsk = viewModel::ask,
        onStop = viewModel::stop,
        onRetry = viewModel::retry,
        onSave = viewModel::saveAsNote,
        onOpenSource = { ref -> onOpenSource(ref.itemId, ref.chunkIndex ?: -1) },
        onOpenModels = onOpenModels,
    )
}

@Composable
internal fun toolName(tool: DocumentTool): String = stringResource(
    when (tool) {
        DocumentTool.SUMMARY -> R.string.feature_documents_ai_summary
        DocumentTool.NOTES -> R.string.feature_documents_ai_notes
        DocumentTool.ASK -> R.string.feature_documents_ai_ask
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentAiContent(
    state: DocumentAiState,
    onBack: () -> Unit,
    onAsk: (String) -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onSave: (index: Int, title: String) -> Unit,
    onOpenSource: (SourceRef) -> Unit,
    onOpenModels: () -> Unit,
) {
    val name = toolName(state.tool)
    val listState = rememberLazyListState()
    LaunchedEffect(state.answers.size, state.answers.lastOrNull()?.text?.length) {
        if (state.answers.isNotEmpty()) listState.animateScrollToItem(state.answers.size)
    }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.feature_documents_back))
                    }
                },
                title = {
                    Column {
                        Text(name, maxLines = 1)
                        state.title?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(LpSpacing.l),
                verticalArrangement = Arrangement.spacedBy(LpSpacing.m),
                modifier = Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth().testTag("document_ai_list"),
            ) {
                item {
                    Text(
                        stringResource(if (state.tool == DocumentTool.ASK) R.string.feature_documents_ai_ask_intro else R.string.feature_documents_ai_intro),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                itemsIndexed(state.answers) { i, answer ->
                    val noteTitle = stringResource(R.string.feature_documents_ai_note_title, answer.question ?: name, state.title.orEmpty())
                    AnswerCard(
                        answer = answer,
                        engine = state.engine,
                        isLast = i == state.answers.lastIndex,
                        onStop = onStop,
                        onRetry = onRetry,
                        onSave = { onSave(i, noteTitle) },
                        onOpenSource = onOpenSource,
                        onOpenModels = onOpenModels,
                        modifier = Modifier.testTag("document_ai_answer_$i"),
                    )
                }
            }
            if (state.tool == DocumentTool.ASK) QuestionBar(busy = state.running, onAsk = onAsk, onStop = onStop)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnswerCard(
    answer: AiAnswer,
    engine: EngineState,
    isLast: Boolean,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onSave: () -> Unit,
    onOpenSource: (SourceRef) -> Unit,
    onOpenModels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(Modifier.padding(LpSpacing.m), verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            answer.question?.let { Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
            if (answer.running && answer.text.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        stringResource(if (engine == EngineState.Loading) R.string.feature_documents_ai_loading else R.string.feature_documents_ai_reading),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (answer.text.isNotEmpty()) {
                SelectionContainer { Text(answer.text.plainText(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("document_ai_text")) }
            }
            answer.error?.let { error ->
                Text(errorText(error), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("document_ai_error"))
            }
            if (!answer.running && answer.error == null && !answer.complete) {
                Text(stringResource(R.string.feature_documents_ai_partial), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (answer.sources.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                    answer.sources.forEach { ref ->
                        AssistChip(
                            onClick = { onOpenSource(ref) },
                            label = { Text(ref.page?.let { stringResource(R.string.feature_documents_page, it) } ?: stringResource(R.string.feature_documents_ai_source_part, (ref.chunkIndex ?: 0) + 1)) },
                            leadingIcon = { Icon(Icons.Outlined.Description, null, Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("document_ai_source_${ref.chunkIndex ?: 0}"),
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s), verticalAlignment = Alignment.CenterVertically) {
                when {
                    answer.running -> OutlinedButton(onClick = onStop, modifier = Modifier.testTag("document_ai_stop")) {
                        Icon(Icons.Outlined.Stop, null, Modifier.size(18.dp))
                        Text(stringResource(R.string.feature_documents_ai_stop), Modifier.padding(start = LpSpacing.xs))
                    }
                    answer.error == HelperError.NO_MODEL -> TextButton(onClick = onOpenModels) { Text(stringResource(R.string.feature_documents_ai_set_up)) }
                    answer.error != null && answer.error != HelperError.NOT_FOUND && isLast -> OutlinedButton(onClick = onRetry, modifier = Modifier.testTag("document_ai_retry")) {
                        Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp))
                        Text(stringResource(R.string.feature_documents_ai_retry), Modifier.padding(start = LpSpacing.xs))
                    }
                    answer.error == null && answer.text.isNotBlank() -> if (answer.savedNoteId == null) {
                        OutlinedButton(onClick = onSave, modifier = Modifier.testTag("document_ai_save")) {
                            Icon(Icons.AutoMirrored.Outlined.NoteAdd, null, Modifier.size(18.dp))
                            Text(stringResource(R.string.feature_documents_ai_save), Modifier.padding(start = LpSpacing.xs))
                        }
                    } else {
                        Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.feature_documents_ai_saved), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun errorText(error: HelperError): String = stringResource(
    when (error) {
        HelperError.NO_MODEL -> R.string.feature_documents_ai_no_model
        HelperError.NOT_FOUND -> R.string.feature_documents_ai_not_found
        HelperError.DOCUMENT_GONE -> R.string.feature_documents_gone
        HelperError.CANCELLED -> R.string.feature_documents_ai_stopped
        HelperError.FAILED -> R.string.feature_documents_ai_failed
    },
)

@Composable
private fun QuestionBar(busy: Boolean, onAsk: (String) -> Unit, onStop: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val send = { if (!busy && text.isNotBlank()) { onAsk(text); text = "" } }
    Surface(tonalElevation = 2.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LpSpacing.s),
            modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.m, vertical = LpSpacing.s),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(500) },
                placeholder = { Text(stringResource(R.string.feature_documents_ai_question_hint)) },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.weight(1f).testTag("document_ai_question"),
            )
            if (busy) {
                FilledIconButton(onClick = onStop) { Icon(Icons.Outlined.Stop, contentDescription = stringResource(R.string.feature_documents_ai_stop)) }
            } else {
                FilledIconButton(onClick = send, enabled = text.isNotBlank(), modifier = Modifier.testTag("document_ai_send")) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = stringResource(R.string.feature_documents_ai_send))
                }
            }
        }
    }
}
