package com.lifepilot.feature.assistant

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.designsystem.component.LpEmptyState
import com.lifepilot.domain.ai.Memory
import com.lifepilot.domain.ai.MemoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class MemoryViewModel @Inject constructor(private val memories: MemoryRepository) : ViewModel() {
    val items: StateFlow<List<Memory>?> = memories.observeMemories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(id: Long?, text: String) = viewModelScope.launch {
        if (text.isBlank()) return@launch
        if (id == null) memories.add(text) else memories.update(id, text)
    }

    fun delete(id: Long) = viewModelScope.launch { memories.delete(id) }

    fun deleteAll() = viewModelScope.launch { memories.deleteAll() }
}

/** Every memory the assistant uses, visible and editable. Nothing hidden. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(onBack: () -> Unit, viewModel: MemoryViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    // null id with non-null text = adding; id set = editing.
    var editing by remember { mutableStateOf<Pair<Long?, String>?>(null) }
    var toDelete by remember { mutableStateOf<Memory?>(null) }
    var deleteAll by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_assistant_memory_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.feature_assistant_back)) }
                },
                actions = {
                    if (!items.isNullOrEmpty()) {
                        IconButton(onClick = { deleteAll = true }) { Icon(Icons.Outlined.DeleteSweep, stringResource(R.string.feature_assistant_forget_all)) }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = null to "" },
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text(stringResource(R.string.feature_assistant_memory_add)) },
                modifier = Modifier.testTag("memory_add"),
            )
        },
    ) { padding ->
        val list = items
        if (list != null && list.isEmpty()) {
            LpEmptyState(
                icon = Icons.Outlined.Psychology,
                title = stringResource(R.string.feature_assistant_memory_empty),
                message = stringResource(R.string.feature_assistant_memory_empty_desc),
                modifier = Modifier.padding(padding),
            )
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                items(list.orEmpty(), key = { it.id }) { m ->
                    ListItem(
                        headlineContent = { Text(m.text) },
                        trailingContent = {
                            IconButton(onClick = { toDelete = m }) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.feature_assistant_delete)) }
                        },
                        modifier = Modifier.clickable { editing = m.id to m.text },
                    )
                }
            }
        }
    }

    editing?.let { (id, initial) ->
        // Cursor at the end, and the keyboard open, so typing adds to what is there.
        var field by remember(id) { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
        val text = field.text
        val focus = remember { FocusRequester() }
        LaunchedEffect(id) { runCatching { focus.requestFocus() } }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(if (id == null) R.string.feature_assistant_memory_add else R.string.feature_assistant_memory_edit)) },
            text = {
                OutlinedTextField(
                    value = field,
                    onValueChange = { if (it.text.length <= MemoryRepository.MAX_LENGTH) field = it },
                    label = { Text(stringResource(R.string.feature_assistant_memory_text)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("memory_text"),
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.save(id, text); editing = null }, enabled = text.isNotBlank()) {
                    Text(stringResource(R.string.feature_assistant_save))
                }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.feature_assistant_cancel)) } },
        )
    }
    toDelete?.let { m ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.feature_assistant_delete_memory_title)) },
            text = { Text(m.text) },
            confirmButton = { TextButton(onClick = { viewModel.delete(m.id); toDelete = null }) { Text(stringResource(R.string.feature_assistant_delete)) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.feature_assistant_cancel)) } },
        )
    }
    if (deleteAll) {
        AlertDialog(
            onDismissRequest = { deleteAll = false },
            title = { Text(stringResource(R.string.feature_assistant_forget_all)) },
            text = { Text(stringResource(R.string.feature_assistant_forget_all_desc)) },
            confirmButton = { TextButton(onClick = { viewModel.deleteAll(); deleteAll = false }) { Text(stringResource(R.string.feature_assistant_delete)) } },
            dismissButton = { TextButton(onClick = { deleteAll = false }) { Text(stringResource(R.string.feature_assistant_cancel)) } },
        )
    }
}
