package com.lifepilot.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.domain.ai.ChatRole
import com.lifepilot.domain.ai.EngineState
import com.lifepilot.domain.ai.StoredMessage
import com.lifepilot.core.designsystem.theme.LpSpacing

/** The assistant chat: type a request, get an answer or an action that really runs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
    openConversationId: Long?,
    onConversationOpened: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenModels: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    // A conversation picked in History opens here.
    LaunchedEffect(Unit) { viewModel.warmUp() }
    LaunchedEffect(openConversationId) {
        if (openConversationId != null) {
            viewModel.open(openConversationId.takeIf { it > 0 })
            onConversationOpened()
        }
    }
    // Keep the newest message in view.
    val itemCount = state.messages.size + (if (state.live != null) 1 else 0) +
        (if (state.pending != null) 1 else 0) + (if (state.choices.isNotEmpty()) 1 else 0)
    LaunchedEffect(itemCount, state.live?.text?.length) {
        if (itemCount > 0) listState.animateScrollToItem(itemCount - 1)
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_assistant_title)) },
                actions = {
                    IconButton(onClick = { viewModel.open(null) }, enabled = !state.busy, modifier = Modifier.testTag("chat_new")) {
                        Icon(Icons.Outlined.EditNote, contentDescription = stringResource(R.string.feature_assistant_new_chat))
                    }
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Outlined.History, contentDescription = stringResource(R.string.feature_assistant_history))
                    }
                    IconButton(onClick = onOpenMemory) {
                        Icon(Icons.Outlined.Psychology, contentDescription = stringResource(R.string.feature_assistant_memory))
                    }
                    IconButton(onClick = onOpenModels) {
                        Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.feature_assistant_models))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
        ) {
            EngineBanner(state.engine, onOpenModels)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (state.messages.isEmpty() && state.live == null) {
                    Welcome(hasModel = state.engine !is EngineState.NoModel, onSuggestion = { input = it })
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(LpSpacing.l),
                        verticalArrangement = Arrangement.spacedBy(LpSpacing.m),
                        modifier = Modifier.fillMaxSize().testTag("chat_list"),
                    ) {
                        items(state.messages, key = { it.id }) { MessageBubble(it) }
                        state.live?.let { live ->
                            item(key = "live") { LiveBubble(live) }
                        }
                        state.pending?.let {
                            item(key = "pending") {
                                Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                                    Button(onClick = viewModel::confirm, modifier = Modifier.testTag("chat_confirm")) {
                                        Text(stringResource(R.string.feature_assistant_confirm))
                                    }
                                    OutlinedButton(onClick = viewModel::decline, modifier = Modifier.testTag("chat_decline")) {
                                        Text(stringResource(R.string.feature_assistant_cancel))
                                    }
                                }
                            }
                        }
                        if (state.choices.isNotEmpty()) {
                            item(key = "choices") {
                                Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                                    state.choices.forEachIndexed { i, choice ->
                                        OutlinedButton(onClick = { viewModel.choose(choice) }, modifier = Modifier.testTag("chat_choice_$i")) {
                                            Text(choice.label)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            InputBar(
                text = input,
                onTextChange = { input = it },
                busy = state.busy,
                onSend = {
                    viewModel.send(input)
                    input = ""
                },
                onStop = viewModel::stop,
            )
        }
    }
}

@Composable
private fun EngineBanner(engine: EngineState, onOpenModels: () -> Unit) {
    val text = when (engine) {
        EngineState.NoModel -> stringResource(R.string.feature_assistant_no_model)
        is EngineState.Failed -> engine.message
        EngineState.Loading -> stringResource(R.string.feature_assistant_loading)
        else -> null
    } ?: return
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = LpSpacing.l, vertical = LpSpacing.s),
        ) {
            if (engine == EngineState.Loading) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Box(Modifier.size(LpSpacing.s))
            }
            Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            if (engine == EngineState.NoModel || engine is EngineState.Failed) {
                TextButton(onClick = onOpenModels) { Text(stringResource(R.string.feature_assistant_set_up)) }
            }
        }
    }
}

@Composable
private fun Welcome(hasModel: Boolean, onSuggestion: (String) -> Unit) {
    val suggestions = listOf(
        stringResource(R.string.feature_assistant_try_1),
        stringResource(R.string.feature_assistant_try_2),
        stringResource(R.string.feature_assistant_try_3),
        stringResource(R.string.feature_assistant_try_4),
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(LpSpacing.m, Alignment.CenterVertically),
        modifier = Modifier.fillMaxSize().padding(LpSpacing.xl),
    ) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(72.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(36.dp))
            }
        }
        Text(stringResource(R.string.feature_assistant_welcome_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(if (hasModel) R.string.feature_assistant_welcome else R.string.feature_assistant_welcome_no_model),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        suggestions.forEach { s ->
            OutlinedButton(onClick = { onSuggestion(s) }, modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()) { Text(s) }
        }
    }
}

@Composable
private fun MessageBubble(message: StoredMessage) {
    val mine = message.role == ChatRole.USER
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.widthIn(max = 520.dp),
        ) {
            Column(Modifier.padding(LpSpacing.m), verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                SelectionContainer { Text(message.text, style = MaterialTheme.typography.bodyLarge) }
                actionLabel(message.actionLabel)?.let { label ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                        Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveBubble(live: LiveReply) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.widthIn(max = 520.dp).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(Modifier.padding(LpSpacing.m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
            if (live.thinking || live.text.isEmpty()) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.feature_assistant_thinking), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(live.text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun InputBar(text: String, onTextChange: (String) -> Unit, busy: Boolean, onSend: () -> Unit, onStop: () -> Unit) {
    Surface(tonalElevation = 2.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LpSpacing.s),
            modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.m, vertical = LpSpacing.s),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                placeholder = { Text(stringResource(R.string.feature_assistant_hint)) },
                maxLines = 5,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (!busy) onSend() }),
                modifier = Modifier.weight(1f).testTag("chat_input"),
            )
            if (busy) {
                FilledIconButton(onClick = onStop, modifier = Modifier.testTag("chat_stop")) {
                    Icon(Icons.Outlined.Stop, contentDescription = stringResource(R.string.feature_assistant_stop))
                }
            } else {
                FilledIconButton(onClick = onSend, enabled = text.isNotBlank(), modifier = Modifier.testTag("chat_send")) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = stringResource(R.string.feature_assistant_send))
                }
            }
        }
    }
}

@Composable
private fun actionLabel(label: String?): String? = when (label) {
    "task_added" -> stringResource(R.string.feature_assistant_label_task_added)
    "reminder_added" -> stringResource(R.string.feature_assistant_label_reminder_added)
    "task_done" -> stringResource(R.string.feature_assistant_label_task_done)
    "task_deleted" -> stringResource(R.string.feature_assistant_label_task_deleted)
    "note_saved" -> stringResource(R.string.feature_assistant_label_note_saved)
    "memory_saved" -> stringResource(R.string.feature_assistant_label_memory_saved)
    "memory_deleted" -> stringResource(R.string.feature_assistant_label_memory_deleted)
    "habit_done" -> stringResource(R.string.feature_assistant_label_habit_done)
    "focus_started" -> stringResource(R.string.feature_assistant_label_focus_started)
    else -> null
}
