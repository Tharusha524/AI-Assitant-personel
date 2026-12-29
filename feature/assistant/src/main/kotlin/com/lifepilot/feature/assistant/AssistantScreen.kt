package com.lifepilot.feature.assistant

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Face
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
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.LinearProgressIndicator
import com.lifepilot.domain.voice.ListenResult
import com.lifepilot.domain.voice.ListenState
import com.lifepilot.domain.voice.SpeakResult
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.remember
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.agent.knowledge.AssistantMode
import com.lifepilot.agent.knowledge.plainText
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
    onOpenRoboFace: () -> Unit = {},
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val voiceProblem = state.voiceProblem?.let {
        stringResource(if (it == SpeakResult.NO_VOICE) R.string.feature_assistant_voice_no_voice else R.string.feature_assistant_voice_no_engine)
    }
    // Shown in the screen's own scope: clearing the problem must not cancel the message.
    val scope = rememberCoroutineScope()
    LaunchedEffect(voiceProblem) {
        if (voiceProblem != null) {
            viewModel.clearVoiceProblem()
            scope.launch { snackbar.showSnackbar(voiceProblem) }
        }
    }
    // Spoken words go into the message box, to check before sending.
    LaunchedEffect(state.heard) {
        state.heard?.let { said ->
            input = listOf(input.trim(), said).filter { it.isNotEmpty() }.joinToString(" ")
            viewModel.heardShown()
        }
    }
    val listenProblem = state.listenProblem?.let { listenMessage(it) }
    LaunchedEffect(listenProblem) {
        if (listenProblem != null) {
            viewModel.clearListenProblem()
            scope.launch { snackbar.showSnackbar(listenProblem) }
        }
    }
    val context = LocalContext.current
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.listen() else viewModel.showListenProblem(ListenResult.NoPermission)
    }
    val onMic = {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            viewModel.listen()
        } else {
            askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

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
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_assistant_title)) },
                actions = {
                    IconButton(onClick = onOpenRoboFace, modifier = Modifier.testTag("chat_roboface")) {
                        Icon(Icons.Outlined.Face, contentDescription = stringResource(R.string.feature_assistant_roboface))
                    }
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
                        items(state.messages, key = { it.id }) { message ->
                            MessageBubble(message, speaking = state.speakingId == message.id, onSpeak = { viewModel.readAloud(message) })
                        }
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
            ModeChips(state.mode, enabled = !state.busy && !state.listening, onMode = viewModel::setMode)
            if (state.listening) {
                ListenBar(state.listen, onDone = viewModel::finishListening, onCancel = viewModel::cancelListening)
            } else {
                InputBar(
                    text = input,
                    onTextChange = { input = it },
                    mode = state.mode,
                    busy = state.busy,
                    onSend = {
                        viewModel.send(input)
                        input = ""
                    },
                    onStop = viewModel::stop,
                    onMic = onMic,
                )
            }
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
        stringResource(R.string.feature_assistant_try_5),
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
internal fun MessageBubble(message: StoredMessage, speaking: Boolean = false, onSpeak: (() -> Unit)? = null) {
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
                SelectionContainer { MessageText(message.text) }
                if (message.byVoice) {
                    Icon(
                        Icons.Outlined.Mic,
                        contentDescription = stringResource(R.string.feature_assistant_by_voice),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.End).size(16.dp).testTag("chat_by_voice"),
                    )
                }
                if (!mine && onSpeak != null) {
                    // Read aloud with the phone's own voice; tap again to stop.
                    IconButton(onClick = onSpeak, modifier = Modifier.align(Alignment.End).size(36.dp).testTag("chat_speak")) {
                        Icon(
                            if (speaking) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = stringResource(if (speaking) R.string.feature_assistant_stop_reading else R.string.feature_assistant_read_aloud),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                message.actionLabel?.let { raw ->
                    // Known keys are actions that ran; any other label lists the files an answer used.
                    val action = actionLabel(raw)
                    // A label starting with "⚠" warns about a dangerous command in a code answer.
                    val warning = action == null && raw.startsWith("⚠")
                    // Under an answer from Wikipedia the second line is the article's address.
                    val article = raw.substringAfter('\n', "").takeIf { it.startsWith("https://") }
                    val links = LocalUriHandler.current
                    val color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LpSpacing.xs),
                        modifier = if (article == null) {
                            Modifier
                        } else {
                            Modifier
                                // A phone without a browser has nothing to open it with.
                                .clickable(onClickLabel = stringResource(R.string.feature_assistant_open_article)) { runCatching { links.openUri(article) } }
                                .heightIn(min = 48.dp)
                        },
                    ) {
                        Icon(
                            when {
                                article != null -> Icons.Outlined.Public
                                action != null -> Icons.Outlined.CheckCircle
                                warning -> Icons.Outlined.WarningAmber
                                else -> Icons.Outlined.Description
                            },
                            null,
                            tint = color,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            if (warning) raw.removePrefix("⚠").trim() else action ?: raw.substringBefore('\n'),
                            style = MaterialTheme.typography.labelMedium,
                            color = color,
                            modifier = Modifier.testTag(
                                when {
                                    action != null -> "chat_action_label"
                                    warning -> "chat_warning"
                                    else -> "chat_sources"
                                },
                            ),
                        )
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
                MessageText(live.text)
            }
        }
    }
}

@Composable
private fun InputBar(
    text: String,
    onTextChange: (String) -> Unit,
    mode: AssistantMode,
    busy: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onMic: () -> Unit,
) {
    Surface(tonalElevation = 2.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LpSpacing.s),
            modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.m, vertical = LpSpacing.s),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                placeholder = {
                    Text(
                        stringResource(
                            when (mode) {
                                AssistantMode.CHAT -> R.string.feature_assistant_hint
                                AssistantMode.MY_FILES -> R.string.feature_assistant_hint_files
                                AssistantMode.STUDY -> R.string.feature_assistant_hint_study
                                AssistantMode.CODE -> R.string.feature_assistant_hint_code
                            },
                        ),
                    )
                },
                maxLines = 5,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (!busy) onSend() }),
                modifier = Modifier.weight(1f).testTag("chat_input"),
            )
            if (busy) {
                FilledIconButton(onClick = onStop, modifier = Modifier.testTag("chat_stop")) {
                    Icon(Icons.Outlined.Stop, contentDescription = stringResource(R.string.feature_assistant_stop))
                }
            } else if (text.isBlank()) {
                // Talk instead of typing; the words appear in the box to check before sending.
                FilledIconButton(onClick = onMic, modifier = Modifier.testTag("chat_mic")) {
                    Icon(Icons.Outlined.Mic, contentDescription = stringResource(R.string.feature_assistant_talk))
                }
            } else {
                FilledIconButton(onClick = onSend, modifier = Modifier.testTag("chat_send")) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = stringResource(R.string.feature_assistant_send))
                }
            }
        }
    }
}

/** Shown instead of the message box while the microphone is on. */
@Composable
internal fun ListenBar(listen: ListenState, onDone: () -> Unit, onCancel: () -> Unit) {
    Surface(tonalElevation = 2.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LpSpacing.s),
            modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.m, vertical = LpSpacing.s).testTag("chat_listen_bar"),
        ) {
            IconButton(onClick = onCancel, modifier = Modifier.testTag("chat_listen_cancel")) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.feature_assistant_cancel))
            }
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                when (listen) {
                    is ListenState.Listening -> {
                        Text(stringResource(R.string.feature_assistant_listening), style = MaterialTheme.typography.bodyLarge)
                        LinearProgressIndicator(progress = { listen.level }, modifier = Modifier.fillMaxWidth())
                    }
                    else -> {
                        Text(stringResource(R.string.feature_assistant_transcribing), style = MaterialTheme.typography.bodyLarge)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
            if (listen is ListenState.Listening) {
                FilledIconButton(onClick = onDone, modifier = Modifier.testTag("chat_listen_done")) {
                    Icon(Icons.Outlined.Check, contentDescription = stringResource(R.string.feature_assistant_listen_done))
                }
            }
        }
    }
}

@Composable
private fun listenMessage(problem: ListenResult): String? = when (problem) {
    ListenResult.NothingHeard -> stringResource(R.string.feature_assistant_listen_nothing)
    ListenResult.NoModel -> stringResource(R.string.feature_assistant_listen_no_model)
    ListenResult.NoPermission -> stringResource(R.string.feature_assistant_listen_no_permission)
    ListenResult.MicBusy -> stringResource(R.string.feature_assistant_listen_mic_busy)
    ListenResult.Failed -> stringResource(R.string.feature_assistant_listen_failed)
    is ListenResult.Heard, ListenResult.Cancelled -> null
}

/** Chat (can do things), answers from the user's files, a tutor, or a coding helper. */
@Composable
private fun ModeChips(mode: AssistantMode, enabled: Boolean, onMode: (AssistantMode) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(LpSpacing.s),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = LpSpacing.m),
    ) {
        AssistantMode.entries.forEach { m ->
            val (icon, label) = when (m) {
                AssistantMode.CHAT -> Icons.Outlined.AutoAwesome to R.string.feature_assistant_mode_chat
                AssistantMode.MY_FILES -> Icons.Outlined.FolderOpen to R.string.feature_assistant_mode_files
                AssistantMode.STUDY -> Icons.Outlined.School to R.string.feature_assistant_mode_study
                AssistantMode.CODE -> Icons.Outlined.Code to R.string.feature_assistant_mode_code
            }
            FilterChip(
                selected = m == mode,
                onClick = { onMode(m) },
                enabled = enabled,
                label = { Text(stringResource(label)) },
                leadingIcon = { Icon(icon, null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("chat_mode_${m.name.lowercase()}"),
            )
        }
    }
}

/** Message text with ``` code blocks shown in a code font that scrolls sideways. */
@Composable
internal fun MessageText(raw: String) {
    val text = raw.plainText()
    val parts = text.split("```")
    if (parts.size == 1) {
        ProseText(text)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
        parts.forEachIndexed { i, part ->
            if (i % 2 == 0) {
                part.trim().takeIf { it.isNotEmpty() }?.let { ProseText(it) }
            } else {
                // The first line of a block may name the language ("kotlin", "sql").
                val lines = part.trimEnd().lines()
                val code = (if (lines.first().matches(Regex("[A-Za-z+#-]{0,15}"))) lines.drop(1) else lines).joinToString("\n").trimIndent().trimEnd()
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        code,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        softWrap = false,
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(LpSpacing.s).testTag("chat_code"),
                    )
                }
            }
        }
    }
}

/** Plain text where `inline code` is shown in a code font instead of with backticks. */
@Composable
private fun ProseText(text: String) {
    val codeStyle = SpanStyle(fontFamily = FontFamily.Monospace, background = MaterialTheme.colorScheme.surfaceContainerLowest)
    val styled = remember(text, codeStyle) {
        buildAnnotatedString {
            text.split('`').forEachIndexed { i, piece ->
                // Odd pieces sit between two backticks; a lone backtick at the end stays as text.
                if (i % 2 == 1 && i < text.count { it == '`' }) withStyle(codeStyle) { append(piece) } else append(if (i % 2 == 1) "`$piece" else piece)
            }
        }
    }
    Text(styled, style = MaterialTheme.typography.bodyLarge)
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
    "phone_done" -> stringResource(R.string.feature_assistant_label_phone)
    else -> null
}
