package com.lifepilot.feature.assistant

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.designsystem.component.LpSectionHeader
import com.lifepilot.core.designsystem.component.LpSegmentedChoice
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.llm.DeviceCapacity
import com.lifepilot.core.llm.ImportState
import com.lifepilot.core.llm.InstalledModel
import com.lifepilot.core.llm.ModelManager
import com.lifepilot.domain.ai.AiSettings
import com.lifepilot.domain.ai.AiSettingsRepository
import com.lifepilot.domain.ai.EngineState
import com.lifepilot.domain.ai.LanguageModel
import com.lifepilot.domain.ai.ReplyLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ModelsViewModel @Inject constructor(
    private val manager: ModelManager,
    private val settingsRepository: AiSettingsRepository,
    private val model: LanguageModel,
) : ViewModel() {
    val installed = MutableStateFlow<List<InstalledModel>?>(null)
    val capacity = MutableStateFlow<DeviceCapacity?>(null)
    val importState: StateFlow<ImportState> = manager.importState
    val engine: StateFlow<EngineState> = model.state
    val settings: StateFlow<AiSettings> = settingsRepository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiSettings())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            installed.value = manager.installed()
            capacity.value = manager.capacity()
        }
    }

    fun import(uri: Uri) = viewModelScope.launch {
        manager.import(uri)
        refresh()
    }

    fun activate(fileName: String) = viewModelScope.launch {
        manager.activate(fileName)
        refresh()
    }

    fun delete(fileName: String) = viewModelScope.launch {
        manager.delete(fileName)
        refresh()
    }

    fun clearImport() = manager.clearImportState()
    fun unloadNow() = viewModelScope.launch { model.unload() }
    fun setContext(tokens: Int) = viewModelScope.launch { settingsRepository.setContextSize(tokens) }
    fun setUnload(minutes: Int) = viewModelScope.launch { settingsRepository.setUnloadAfterMinutes(minutes) }
    fun setBattery(on: Boolean) = viewModelScope.launch { settingsRepository.setBatterySaver(on) }
    fun setLanguage(language: ReplyLanguage) = viewModelScope.launch { settingsRepository.setReplyLanguage(language) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(onBack: () -> Unit, viewModel: ModelsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val installed by viewModel.installed.collectAsStateWithLifecycle()
    val capacity by viewModel.capacity.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val engine by viewModel.engine.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var toDelete by remember { mutableStateOf<InstalledModel?>(null) }
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.import(uri) }
    LaunchedEffect(Unit) { viewModel.clearImport() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_assistant_models_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.feature_assistant_back)) }
                },
            )
        },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(LpSpacing.s),
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(LpSpacing.l),
        ) {
            Text(stringResource(R.string.feature_assistant_privacy), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            LpSectionHeader(stringResource(R.string.feature_assistant_phone))
            capacity?.let { c ->
                Text(stringResource(R.string.feature_assistant_phone_ram, size(c.totalRamBytes), size(c.availableRamBytes)))
                Text(stringResource(R.string.feature_assistant_phone_storage, size(c.freeStorageBytes)))
                Text(
                    stringResource(
                        R.string.feature_assistant_phone_cpu,
                        c.cpuCores,
                        stringResource(if (c.hasDotProduct) R.string.feature_assistant_phone_dotprod else R.string.feature_assistant_phone_no_dotprod),
                    ),
                )
                if (!c.supported64Bit) Text(stringResource(R.string.feature_assistant_phone_not_64), color = MaterialTheme.colorScheme.error)
            }

            LpSectionHeader(stringResource(R.string.feature_assistant_installed))
            when (val s = importState) {
                is ImportState.Copying -> {
                    val percent = if (s.totalBytes > 0) (s.copiedBytes * 100 / s.totalBytes).toInt() else 0
                    Text(stringResource(R.string.feature_assistant_importing, s.fileName, percent))
                    LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                }
                is ImportState.Failed -> Text(s.message, color = MaterialTheme.colorScheme.error)
                is ImportState.Done -> Text(stringResource(R.string.feature_assistant_import_done, s.fileName), color = MaterialTheme.colorScheme.primary)
                ImportState.Idle -> Unit
            }
            val list = installed
            if (list != null && list.isEmpty()) Text(stringResource(R.string.feature_assistant_none_installed))
            list.orEmpty().forEach { m ->
                Card(Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                    Column(Modifier.padding(LpSpacing.m), verticalArrangement = Arrangement.spacedBy(LpSpacing.xs)) {
                        Text(m.info?.name ?: m.fileName, style = MaterialTheme.typography.titleMedium)
                        val ram = m.estimatedRamBytes(settings.contextSize)
                        Text(
                            stringResource(
                                R.string.feature_assistant_model_details,
                                size(m.sizeBytes),
                                listOfNotNull(m.info?.sizeLabel, m.info?.quantization, m.info?.architecture).joinToString(" ")
                                    .ifEmpty { stringResource(R.string.feature_assistant_unknown) },
                                size(ram),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (capacity != null && ram > capacity!!.availableRamBytes) {
                            Text(stringResource(R.string.feature_assistant_model_too_big), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                            if (m.active) {
                                Text(stringResource(R.string.feature_assistant_active), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                            } else {
                                OutlinedButton(onClick = { viewModel.activate(m.fileName) }) { Text(stringResource(R.string.feature_assistant_use)) }
                            }
                            Row(Modifier.weight(1f)) {}
                            IconButton(onClick = { toDelete = m }) { Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.feature_assistant_delete)) }
                        }
                    }
                }
            }
            Button(
                onClick = { picker.launch(arrayOf("application/octet-stream", "*/*")) },
                enabled = importState !is ImportState.Copying,
                modifier = Modifier.testTag("models_import"),
            ) {
                Icon(Icons.Outlined.FileOpen, null)
                Text(stringResource(R.string.feature_assistant_import), Modifier.padding(start = LpSpacing.s))
            }

            LpSectionHeader(stringResource(R.string.feature_assistant_status))
            Text(
                when (val e = engine) {
                    is EngineState.Ready -> stringResource(R.string.feature_assistant_status_ready, e.info.description)
                    is EngineState.Failed -> e.message
                    EngineState.Loading -> stringResource(R.string.feature_assistant_loading)
                    EngineState.NoModel -> stringResource(R.string.feature_assistant_no_model)
                    EngineState.Idle -> stringResource(R.string.feature_assistant_status_idle)
                },
            )
            if (engine is EngineState.Ready) {
                OutlinedButton(onClick = { viewModel.unloadNow() }) { Text(stringResource(R.string.feature_assistant_unload_now)) }
            }

            LpSectionHeader(stringResource(R.string.feature_assistant_settings))
            Text(stringResource(R.string.feature_assistant_reply_language), style = MaterialTheme.typography.titleSmall)
            LpSegmentedChoice(
                options = ReplyLanguage.entries,
                selected = settings.replyLanguage,
                onSelect = viewModel::setLanguage,
                label = {
                    stringResource(
                        when (it) {
                            ReplyLanguage.SAME_AS_USER -> R.string.feature_assistant_lang_same
                            ReplyLanguage.ENGLISH -> R.string.feature_assistant_lang_en
                            ReplyLanguage.SINHALA -> R.string.feature_assistant_lang_si
                        },
                    )
                },
            )
            Text(stringResource(R.string.feature_assistant_context), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.feature_assistant_context_desc), style = MaterialTheme.typography.bodySmall)
            LpSegmentedChoice(options = AiSettings.CONTEXT_CHOICES, selected = settings.contextSize, onSelect = viewModel::setContext, label = { it.toString() })
            Text(stringResource(R.string.feature_assistant_unload), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.feature_assistant_unload_desc), style = MaterialTheme.typography.bodySmall)
            LpSegmentedChoice(
                options = AiSettings.UNLOAD_CHOICES,
                selected = settings.unloadAfterMinutes,
                onSelect = viewModel::setUnload,
                label = { stringResource(R.string.feature_assistant_minutes, it) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.feature_assistant_battery)) },
                supportingContent = { Text(stringResource(R.string.feature_assistant_battery_desc)) },
                trailingContent = { Switch(checked = settings.batterySaver, onCheckedChange = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.toggleable(value = settings.batterySaver, role = Role.Switch, onValueChange = viewModel::setBattery),
            )
        }
    }

    toDelete?.let { m ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.feature_assistant_delete_model_title, m.info?.name ?: m.fileName)) },
            text = { Text(stringResource(R.string.feature_assistant_delete_model_desc, size(m.sizeBytes))) },
            confirmButton = { TextButton(onClick = { viewModel.delete(m.fileName); toDelete = null }) { Text(stringResource(R.string.feature_assistant_delete)) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.feature_assistant_cancel)) } },
        )
    }
}
