package com.lifepilot.feature.settings.lock

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.domain.model.AppLockSettings
import com.lifepilot.domain.model.LockTimeout
import com.lifepilot.domain.model.PinCheck
import com.lifepilot.domain.model.PinPolicy
import com.lifepilot.domain.repository.AppLockRepository
import com.lifepilot.feature.settings.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SecurityViewModel @Inject constructor(private val repository: AppLockRepository) : ViewModel() {

    val settings: StateFlow<AppLockSettings?> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setPin(pin: String) {
        viewModelScope.launch { repository.setPin(pin.toCharArray()) }
    }

    /** Turning the lock off or changing the PIN first asks for the current PIN. */
    fun verify(pin: String, onResult: (PinCheck) -> Unit) {
        viewModelScope.launch { onResult(repository.checkPin(pin.toCharArray())) }
    }

    fun disable() {
        viewModelScope.launch { repository.disable() }
    }

    fun setBiometric(enabled: Boolean) {
        viewModelScope.launch { repository.setBiometric(enabled) }
    }

    fun setTimeout(timeout: LockTimeout) {
        viewModelScope.launch { repository.setTimeout(timeout) }
    }
}

private enum class PinFlow { NONE, NEW, CHECK_TO_DISABLE, CHECK_TO_CHANGE }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySettingsRows(viewModel: SecurityViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val current = settings ?: return
    val context = LocalContext.current
    val hasBiometric = remember { biometricAvailable(context) }
    var flow by rememberSaveable { mutableStateOf(PinFlow.NONE) }
    var checkError by rememberSaveable { mutableStateOf<String?>(null) }
    val wrongText = stringResource(R.string.feature_settings_lock_check_wrong)
    val waitText = stringResource(R.string.feature_settings_lock_check_wait)

    Column {
        ListItem(
            headlineContent = { Text(stringResource(R.string.feature_settings_lock)) },
            supportingContent = {
                Text(
                    stringResource(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) R.string.feature_settings_lock_desc
                        else R.string.feature_settings_lock_desc_old,
                    ),
                )
            },
            trailingContent = {
                Switch(checked = current.enabled, onCheckedChange = null, modifier = Modifier.testTag("lock_switch"))
            },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.toggleable(
                value = current.enabled,
                role = Role.Switch,
                onValueChange = { on -> flow = if (on) PinFlow.NEW else PinFlow.CHECK_TO_DISABLE },
            ),
        )
        if (current.enabled) {
            ListItem(
                headlineContent = { Text(stringResource(R.string.feature_settings_lock_change_pin)) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.clickable { flow = PinFlow.CHECK_TO_CHANGE }.testTag("lock_change_pin"),
            )
            if (hasBiometric) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.feature_settings_lock_biometric)) },
                    supportingContent = { Text(stringResource(R.string.feature_settings_lock_biometric_desc)) },
                    trailingContent = {
                        Switch(checked = current.biometric, onCheckedChange = null, modifier = Modifier.testTag("lock_biometric_switch"))
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.toggleable(value = current.biometric, role = Role.Switch, onValueChange = viewModel::setBiometric),
                )
            }
            Column(Modifier.padding(horizontal = LpSpacing.l, vertical = LpSpacing.s), verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                Text(stringResource(R.string.feature_settings_lock_after), style = MaterialTheme.typography.bodyLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                    LockTimeout.entries.forEach { timeout ->
                        FilterChip(
                            selected = current.timeout == timeout,
                            onClick = { viewModel.setTimeout(timeout) },
                            label = { Text(timeoutLabel(timeout)) },
                        )
                    }
                }
            }
        }
    }

    when (flow) {
        PinFlow.NONE -> Unit
        PinFlow.NEW -> NewPinDialog(
            onDismiss = { flow = PinFlow.NONE },
            onDone = { pin -> viewModel.setPin(pin); flow = PinFlow.NONE },
        )
        PinFlow.CHECK_TO_DISABLE, PinFlow.CHECK_TO_CHANGE -> CurrentPinDialog(
            error = checkError,
            onDismiss = { flow = PinFlow.NONE; checkError = null },
            onCheck = { pin ->
                viewModel.verify(pin) { result ->
                    when (result) {
                        PinCheck.Correct -> {
                            checkError = null
                            if (flow == PinFlow.CHECK_TO_DISABLE) {
                                viewModel.disable()
                                flow = PinFlow.NONE
                            } else {
                                flow = PinFlow.NEW
                            }
                        }
                        is PinCheck.Wrong -> checkError = wrongText
                        is PinCheck.Wait -> checkError = waitText
                    }
                }
            },
        )
    }
}

@Composable
private fun timeoutLabel(timeout: LockTimeout): String = stringResource(
    when (timeout) {
        LockTimeout.IMMEDIATELY -> R.string.feature_settings_lock_immediately
        LockTimeout.ONE_MINUTE -> R.string.feature_settings_lock_1_min
        LockTimeout.FIVE_MINUTES -> R.string.feature_settings_lock_5_min
        LockTimeout.FIFTEEN_MINUTES -> R.string.feature_settings_lock_15_min
    },
)

@Composable
private fun NewPinDialog(onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var pin by rememberSaveable { mutableStateOf("") }
    var repeat by rememberSaveable { mutableStateOf("") }
    val valid = PinPolicy.isValid(pin.toCharArray())
    val mismatch = repeat.isNotEmpty() && repeat != pin
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_settings_lock_new_pin)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                PinField(pin, { pin = it }, stringResource(R.string.feature_settings_lock_pin), "lock_new_pin",
                    hint = stringResource(R.string.feature_settings_lock_pin_rule, PinPolicy.MIN_LENGTH, PinPolicy.MAX_LENGTH))
                PinField(repeat, { repeat = it }, stringResource(R.string.feature_settings_lock_pin_repeat), "lock_new_pin_repeat",
                    error = if (mismatch) stringResource(R.string.feature_settings_lock_pin_mismatch) else null)
                Text(stringResource(R.string.feature_settings_lock_pin_warning), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(pin) }, enabled = valid && repeat == pin, modifier = Modifier.testTag("lock_new_pin_save")) {
                Text(stringResource(R.string.feature_settings_lock_turn_on))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_settings_cancel)) } },
    )
}

@Composable
private fun CurrentPinDialog(error: String?, onDismiss: () -> Unit, onCheck: (String) -> Unit) {
    var pin by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_settings_lock_current_pin)) },
        text = { PinField(pin, { pin = it }, stringResource(R.string.feature_settings_lock_pin), "lock_current_pin", error = error) },
        confirmButton = {
            TextButton(onClick = { onCheck(pin); pin = "" }, enabled = pin.length >= PinPolicy.MIN_LENGTH, modifier = Modifier.testTag("lock_current_pin_ok")) {
                Text(stringResource(R.string.feature_settings_lock_continue))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_settings_cancel)) } },
    )
}

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, label: String, tag: String, hint: String? = null, error: String? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onChange(text.filter { it in '0'..'9' }.take(PinPolicy.MAX_LENGTH)) },
        label = { Text(label) },
        isError = error != null,
        supportingText = (error ?: hint)?.let { { Text(it) } },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}
