package com.lifepilot.feature.roboface

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.designsystem.component.LpSectionHeader
import com.lifepilot.core.designsystem.component.LpTimeField
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.is24Hour
import com.lifepilot.core.notifications.ReminderPermissions
import com.lifepilot.domain.model.TimeFormat
import com.lifepilot.domain.repository.UserPreferencesRepository
import com.lifepilot.domain.voice.CheckInKind
import com.lifepilot.domain.voice.RoboFaceSettings
import com.lifepilot.domain.voice.RoboFaceSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject

internal data class RoboFaceSettingsUiState(val settings: RoboFaceSettings, val timeFormat: TimeFormat)

@HiltViewModel
class RoboFaceSettingsViewModel @Inject constructor(
    private val repository: RoboFaceSettingsRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {
    internal val state: StateFlow<RoboFaceSettingsUiState?> =
        combine(repository.settings, preferences.preferences) { s, p -> RoboFaceSettingsUiState(s, p.timeFormat) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setName(name: String) = save { setName(name) }
    fun setSpeakReminders(on: Boolean) = save { setSpeakReminders(on) }
    fun setOpenFromReminders(on: Boolean) = save { setOpenFromReminders(on) }
    fun setQuietHours(on: Boolean) = save { setQuietHours(on) }
    fun setQuietTimes(from: LocalTime, until: LocalTime) = save { setQuietTimes(from, until) }

    fun setCheckIn(kind: CheckInKind, on: Boolean) = save { setCheckIn(kind, on) }
    fun setCheckInTime(kind: CheckInKind, at: LocalTime) = save { setCheckInTime(kind, at) }

    fun setBubble(on: Boolean) = save { setBubble(on) }

    private fun save(change: suspend RoboFaceSettingsRepository.() -> Unit) {
        viewModelScope.launch { repository.change() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoboFaceSettingsScreen(onBack: () -> Unit, viewModel: RoboFaceSettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_roboface_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.feature_roboface_back)) }
                },
            )
        },
    ) { padding ->
        val (settings, timeFormat) = state ?: return@Scaffold
        val is24 = timeFormat.is24Hour()
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            // Kept here while typing, so saving never moves the cursor.
            var name by rememberSaveable { mutableStateOf(settings.name) }
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(RoboFaceSettings.MAX_NAME)
                    viewModel.setName(name)
                },
                label = { Text(stringResource(R.string.feature_roboface_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(LpSpacing.l).testTag("roboface_name"),
            )
            SwitchRow(R.string.feature_roboface_speak_reminders, R.string.feature_roboface_speak_reminders_desc, settings.speakReminders, "roboface_speak_reminders", viewModel::setSpeakReminders)
            SwitchRow(R.string.feature_roboface_quiet_hours, R.string.feature_roboface_quiet_hours_desc, settings.quietHours, "roboface_quiet_hours", viewModel::setQuietHours)
            if (settings.quietHours) {
                Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.m), modifier = Modifier.padding(horizontal = LpSpacing.l, vertical = LpSpacing.s)) {
                    LpTimeField(
                        label = stringResource(R.string.feature_roboface_quiet_from),
                        time = settings.quietFrom,
                        is24Hour = is24,
                        onTimeChange = { viewModel.setQuietTimes(it, settings.quietUntil) },
                        modifier = Modifier.weight(1f),
                    )
                    LpTimeField(
                        label = stringResource(R.string.feature_roboface_quiet_until),
                        time = settings.quietUntil,
                        is24Hour = is24,
                        onTimeChange = { viewModel.setQuietTimes(settings.quietFrom, it) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            SwitchRow(R.string.feature_roboface_open_from_reminders, R.string.feature_roboface_open_from_reminders_desc, settings.openFromReminders, "roboface_open_from_reminders", viewModel::setOpenFromReminders)
            LpSectionHeader(stringResource(R.string.feature_roboface_check_ins), Modifier.padding(horizontal = LpSpacing.l))
            CheckInRow(CheckInKind.MORNING, settings, is24, viewModel)
            CheckInRow(CheckInKind.EVENING, settings, is24, viewModel)
            BubbleRow(settings.bubble, viewModel::setBubble)
            Text(
                stringResource(R.string.feature_roboface_settings_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(LpSpacing.l),
            )
        }
    }
}

@Composable
private fun CheckInRow(kind: CheckInKind, settings: RoboFaceSettings, is24Hour: Boolean, viewModel: RoboFaceSettingsViewModel) {
    val context = LocalContext.current
    val morning = kind == CheckInKind.MORNING
    var refused by remember { mutableStateOf(false) }
    // A check-in is a notification, so turning one on needs them allowed.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refused = !granted
        if (granted) viewModel.setCheckIn(kind, true)
    }
    SwitchRow(
        if (morning) R.string.feature_roboface_morning else R.string.feature_roboface_evening,
        when {
            refused -> R.string.feature_roboface_check_in_blocked
            morning -> R.string.feature_roboface_morning_desc
            else -> R.string.feature_roboface_evening_desc
        },
        settings.checkInTime(kind) != null,
        if (morning) "roboface_morning" else "roboface_evening",
    ) { on ->
        when {
            !on || ReminderPermissions.notificationsAllowed(context) -> {
                refused = false
                viewModel.setCheckIn(kind, on)
            }
            ReminderPermissions.notificationsNeedRuntimeRequest -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> refused = true
        }
    }
    settings.checkInTime(kind)?.let { at ->
        LpTimeField(
            label = stringResource(R.string.feature_roboface_check_in_time),
            time = at,
            is24Hour = is24Hour,
            onTimeChange = { viewModel.setCheckInTime(kind, it) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = LpSpacing.l, vertical = LpSpacing.s),
        )
    }
}

/** On only when it is both chosen here and allowed by Android; the permission is asked for when turning it on. */
@Composable
private fun BubbleRow(on: Boolean, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ReminderPermissions.overlayAllowed(context)) }
    var explain by rememberSaveable { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    // Looks again on coming back from Android's page.
    LifecycleResumeEffect(Unit) {
        allowed = ReminderPermissions.overlayAllowed(context)
        if (asked) {
            asked = false
            if (allowed) onChange(true)
        }
        onPauseOrDispose {}
    }
    SwitchRow(R.string.feature_roboface_bubble, R.string.feature_roboface_bubble_desc, on && allowed, "roboface_bubble") { turnOn ->
        if (turnOn && !allowed) explain = true else onChange(turnOn)
    }
    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            title = { Text(stringResource(R.string.feature_roboface_bubble)) },
            text = { Text(stringResource(R.string.feature_roboface_bubble_ask)) },
            confirmButton = {
                TextButton(onClick = {
                    explain = false
                    // A few phones have no such page; then the switch simply stays off.
                    asked = runCatching { context.startActivity(ReminderPermissions.overlaySettingsIntent(context)) }.isSuccess
                }) { Text(stringResource(R.string.feature_roboface_bubble_allow)) }
            },
            dismissButton = { TextButton(onClick = { explain = false }) { Text(stringResource(R.string.feature_roboface_cancel)) } },
        )
    }
}

@Composable
private fun SwitchRow(title: Int, description: Int, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(description)) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange).testTag(tag),
    )
}
