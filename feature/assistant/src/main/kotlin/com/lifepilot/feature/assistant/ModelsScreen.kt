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
import com.lifepilot.core.llm.meaning.MeaningModel
import com.lifepilot.core.llm.meaning.MeaningModels
import com.lifepilot.core.llm.whisper.SpeechModel
import com.lifepilot.core.llm.whisper.SpeechModels
import com.lifepilot.domain.voice.SpeakResult
import com.lifepilot.domain.voice.Speaker
import com.lifepilot.domain.voice.SpeakerState
import com.lifepilot.domain.voice.SpeechLanguage
import com.lifepilot.domain.voice.VoiceSettings
import com.lifepilot.domain.voice.VoiceSettingsRepository
import kotlinx.coroutines.flow.map
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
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
    private val voiceRepository: VoiceSettingsRepository,
    private val speaker: Speaker,
    private val speechModels: SpeechModels,
    private val meaningModels: MeaningModels,
) : ViewModel() {
    val meaningModel = MutableStateFlow<MeaningModel?>(null)
    val meaningImport: StateFlow<ImportState> = meaningModels.importState

    fun refreshMeaning() = viewModelScope.launch { meaningModel.value = meaningModels.installed() }
    fun importMeaning(uri: Uri) = viewModelScope.launch {
        meaningModels.import(uri)
        refreshMeaning()
    }
    fun deleteMeaning() = viewModelScope.launch {
        meaningModels.delete()
        refreshMeaning()
    }

    val speechModel = MutableStateFlow<SpeechModel?>(null)
    val speechImport: StateFlow<ImportState> = speechModels.importState

    fun refreshSpeech() = viewModelScope.launch { speechModel.value = speechModels.installed() }
    fun importSpeech(uri: Uri) = viewModelScope.launch {
        speechModels.import(uri)
        refreshSpeech()
    }
    fun deleteSpeech() = viewModelScope.launch {
        speechModels.delete()
        refreshSpeech()
    }
    fun setListenLanguage(language: SpeechLanguage) = viewModelScope.launch { voiceRepository.setListenLanguage(language) }

    val voice: StateFlow<VoiceSettings> = voiceRepository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VoiceSettings())
    val testing: StateFlow<Boolean> = speaker.state.map { it == SpeakerState.Speaking(TEST_KEY) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    /** Null until checked. */
    val sinhalaVoice = MutableStateFlow<Boolean?>(null)
    val voiceProblem = MutableStateFlow<SpeakResult?>(null)

    fun checkVoices() = viewModelScope.launch { sinhalaVoice.value = speaker.supports(SpeechLanguage.SINHALA) }
    fun setSpeakReplies(on: Boolean) = viewModelScope.launch { voiceRepository.setSpeakReplies(on) }
    fun setRate(rate: Float) = viewModelScope.launch { voiceRepository.setSpeechRate(rate) }

    fun testVoice(text: String) {
        if (testing.value) {
            speaker.stop()
            return
        }
        viewModelScope.launch {
            val result = speaker.speak(text, TEST_KEY, SpeechLanguage.ENGLISH, voice.value.speechRate)
            voiceProblem.value = result.takeIf { it == SpeakResult.NO_ENGINE || it == SpeakResult.NO_VOICE || it == SpeakResult.FAILED }
        }
    }

    override fun onCleared() {
        if (testing.value) speaker.stop()
    }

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

    fun clearImport() {
        manager.clearImportState()
        if (meaningModels.importState.value !is ImportState.Copying) meaningModels.clearImportState()
    }
    fun unloadNow() = viewModelScope.launch { model.unload() }
    fun setContext(tokens: Int) = viewModelScope.launch { settingsRepository.setContextSize(tokens) }
    fun setUnload(minutes: Int) = viewModelScope.launch { settingsRepository.setUnloadAfterMinutes(minutes) }
    fun setOnlineLookup(on: Boolean) = viewModelScope.launch { settingsRepository.setOnlineLookup(on) }
    fun setBattery(on: Boolean) = viewModelScope.launch { settingsRepository.setBatterySaver(on) }
    fun setLanguage(language: ReplyLanguage) = viewModelScope.launch { settingsRepository.setReplyLanguage(language) }

    private companion object {
        /** Not a message id: messages start at 1. */
        const val TEST_KEY = -1L
    }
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
    val voice by viewModel.voice.collectAsStateWithLifecycle()
    val testing by viewModel.testing.collectAsStateWithLifecycle()
    val sinhalaVoice by viewModel.sinhalaVoice.collectAsStateWithLifecycle()
    val voiceProblem by viewModel.voiceProblem.collectAsStateWithLifecycle()
    val speechModel by viewModel.speechModel.collectAsStateWithLifecycle()
    val speechImport by viewModel.speechImport.collectAsStateWithLifecycle()
    val speechPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.importSpeech(uri) }
    LaunchedEffect(Unit) {
        viewModel.checkVoices()
        viewModel.refreshSpeech()
        viewModel.refreshMeaning()
    }
    val meaningModel by viewModel.meaningModel.collectAsStateWithLifecycle()
    val meaningImport by viewModel.meaningImport.collectAsStateWithLifecycle()
    val meaningPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.importMeaning(uri) }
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

            LpSectionHeader(stringResource(R.string.feature_assistant_online))
            ListItem(
                headlineContent = { Text(stringResource(R.string.feature_assistant_online_lookup)) },
                supportingContent = { Text(stringResource(R.string.feature_assistant_online_lookup_desc)) },
                trailingContent = { Switch(checked = settings.onlineLookup, onCheckedChange = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .toggleable(value = settings.onlineLookup, role = Role.Switch, onValueChange = viewModel::setOnlineLookup)
                    .testTag("online_lookup"),
            )

            LpSectionHeader(stringResource(R.string.feature_assistant_voice))
            ListItem(
                headlineContent = { Text(stringResource(R.string.feature_assistant_speak_replies)) },
                supportingContent = { Text(stringResource(R.string.feature_assistant_speak_replies_desc)) },
                trailingContent = { Switch(checked = voice.speakReplies, onCheckedChange = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .toggleable(value = voice.speakReplies, role = Role.Switch, onValueChange = viewModel::setSpeakReplies)
                    .testTag("voice_speak_replies"),
            )
            Text(stringResource(R.string.feature_assistant_speech_rate), style = MaterialTheme.typography.titleSmall)
            LpSegmentedChoice(
                options = VoiceSettings.RATE_CHOICES,
                selected = VoiceSettings.RATE_CHOICES.minBy { kotlin.math.abs(it - voice.speechRate) },
                onSelect = viewModel::setRate,
                label = {
                    stringResource(
                        when (VoiceSettings.RATE_CHOICES.indexOf(it)) {
                            0 -> R.string.feature_assistant_rate_slow
                            1 -> R.string.feature_assistant_rate_normal
                            else -> R.string.feature_assistant_rate_fast
                        },
                    )
                },
            )
            Text(stringResource(R.string.feature_assistant_speech_model), style = MaterialTheme.typography.titleSmall)
            Text(
                speechModel?.let { stringResource(R.string.feature_assistant_speech_model_installed, it.label, size(it.sizeBytes)) }
                    ?: stringResource(R.string.feature_assistant_speech_model_none),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("voice_speech_model"),
            )
            when (val s = speechImport) {
                is ImportState.Copying -> {
                    val percent = if (s.totalBytes > 0) (s.copiedBytes * 100 / s.totalBytes).toInt() else 0
                    LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                }
                is ImportState.Failed -> Text(s.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                else -> Unit
            }
            Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                OutlinedButton(onClick = { speechPicker.launch(arrayOf("application/octet-stream", "*/*")) }, enabled = speechImport !is ImportState.Copying) {
                    Text(stringResource(R.string.feature_assistant_speech_model_add))
                }
                if (speechModel != null) {
                    TextButton(onClick = viewModel::deleteSpeech) { Text(stringResource(R.string.feature_assistant_speech_model_delete)) }
                }
            }
            Text(stringResource(R.string.feature_assistant_speech_language), style = MaterialTheme.typography.titleSmall)
            LpSegmentedChoice(
                options = SpeechLanguage.entries,
                selected = voice.listenLanguage,
                onSelect = viewModel::setListenLanguage,
                label = {
                    stringResource(
                        when (it) {
                            SpeechLanguage.ENGLISH -> R.string.feature_assistant_speech_en
                            SpeechLanguage.SINHALA -> R.string.feature_assistant_speech_si
                        },
                    )
                },
            )
            val testText = stringResource(R.string.feature_assistant_voice_test_text)
            OutlinedButton(onClick = { viewModel.testVoice(testText) }, modifier = Modifier.testTag("voice_test")) {
                Icon(if (testing) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp, null)
                Text(stringResource(if (testing) R.string.feature_assistant_stop_reading else R.string.feature_assistant_voice_test), Modifier.padding(start = LpSpacing.s))
            }
            voiceProblem?.let {
                Text(
                    stringResource(if (it == SpeakResult.NO_VOICE) R.string.feature_assistant_voice_no_voice else R.string.feature_assistant_voice_no_engine),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            sinhalaVoice?.let {
                Text(
                    stringResource(if (it) R.string.feature_assistant_voice_sinhala_yes else R.string.feature_assistant_voice_sinhala_no),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("voice_sinhala"),
                )
            }

            LpSectionHeader(stringResource(R.string.feature_assistant_meaning))
            Text(
                meaningModel?.let { stringResource(R.string.feature_assistant_meaning_installed, it.fileName, size(it.sizeBytes)) }
                    ?: stringResource(R.string.feature_assistant_meaning_none),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("meaning_model"),
            )
            when (val s = meaningImport) {
                is ImportState.Copying -> {
                    val percent = if (s.totalBytes > 0) (s.copiedBytes * 100 / s.totalBytes).toInt() else 0
                    LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                }
                is ImportState.Failed -> Text(s.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                else -> Unit
            }
            Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                OutlinedButton(onClick = { meaningPicker.launch(arrayOf("application/octet-stream", "*/*")) }, enabled = meaningImport !is ImportState.Copying) {
                    Text(stringResource(R.string.feature_assistant_meaning_add))
                }
                if (meaningModel != null) {
                    TextButton(onClick = viewModel::deleteMeaning) { Text(stringResource(R.string.feature_assistant_meaning_delete)) }
                }
            }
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
