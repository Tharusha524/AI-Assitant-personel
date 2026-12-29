package com.lifepilot.feature.assistant

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.designsystem.component.LpEmptyState
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.domain.ai.Conversation
import com.lifepilot.domain.ai.ConversationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(private val conversations: ConversationRepository) : ViewModel() {
    val query = MutableStateFlow("")

    /** Show only chats where the user talked. */
    val voiceOnly = MutableStateFlow(false)

    val items: StateFlow<List<Conversation>?> = query.debounce(200).flatMapLatest { q ->
        // A search runs again whenever the chats change, so a deleted chat leaves the results.
        if (q.isBlank()) conversations.observeConversations() else conversations.observeConversations().mapLatest { conversations.search(q) }
    }.combine(voiceOnly) { chats, voice -> if (voice) chats.filter { it.byVoice } else chats }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(id: Long) = viewModelScope.launch { conversations.delete(id) }

    fun deleteAll() = viewModelScope.launch { conversations.deleteAll() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val voiceOnly by viewModel.voiceOnly.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<Conversation?>(null) }
    var deleteAll by remember { mutableStateOf(false) }
    val format = remember { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_assistant_history)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.feature_assistant_back)) }
                },
                actions = {
                    if (!items.isNullOrEmpty() && query.isBlank() && !voiceOnly) {
                        IconButton(onClick = { deleteAll = true }) {
                            Icon(Icons.Outlined.DeleteSweep, stringResource(R.string.feature_assistant_delete_all_chats))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                placeholder = { Text(stringResource(R.string.feature_assistant_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.l, vertical = LpSpacing.s),
            )
            FilterChip(
                selected = voiceOnly,
                onClick = { viewModel.voiceOnly.value = !voiceOnly },
                label = { Text(stringResource(R.string.feature_assistant_voice_chats)) },
                leadingIcon = { Icon(Icons.Outlined.Mic, null) },
                modifier = Modifier.padding(horizontal = LpSpacing.l).testTag("history_voice"),
            )
            val list = items
            if (list != null && list.isEmpty() && query.isBlank()) {
                LpEmptyState(
                    icon = Icons.Outlined.Forum,
                    title = stringResource(if (voiceOnly) R.string.feature_assistant_voice_chats_empty else R.string.feature_assistant_history_empty),
                    message = stringResource(if (voiceOnly) R.string.feature_assistant_voice_chats_empty_desc else R.string.feature_assistant_history_empty_desc),
                )
            } else {
                LazyColumn {
                    items(list.orEmpty(), key = { it.id }) { c ->
                        ListItem(
                            headlineContent = { Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    c.updatedAt.atZone(ZoneId.systemDefault()).format(format) + " · " +
                                        pluralStringResource(R.plurals.feature_assistant_messages, c.messageCount, c.messageCount),
                                )
                            },
                            trailingContent = {
                                IconButton(onClick = { toDelete = c }) {
                                    Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.feature_assistant_delete))
                                }
                            },
                            modifier = Modifier.clickable { onOpen(c.id) },
                        )
                    }
                }
            }
        }
    }

    toDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.feature_assistant_delete_chat_title)) },
            text = { Text(stringResource(R.string.feature_assistant_delete_chat_desc)) },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(c.id); toDelete = null }) { Text(stringResource(R.string.feature_assistant_delete)) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.feature_assistant_cancel)) } },
        )
    }
    if (deleteAll) {
        AlertDialog(
            onDismissRequest = { deleteAll = false },
            title = { Text(stringResource(R.string.feature_assistant_delete_all_chats)) },
            text = { Text(stringResource(R.string.feature_assistant_delete_all_chats_desc)) },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteAll(); deleteAll = false }) { Text(stringResource(R.string.feature_assistant_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleteAll = false }) { Text(stringResource(R.string.feature_assistant_cancel)) } },
        )
    }
}
