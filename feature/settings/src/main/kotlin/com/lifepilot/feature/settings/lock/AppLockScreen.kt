package com.lifepilot.feature.settings.lock

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.domain.model.PinPolicy
import com.lifepilot.feature.settings.R

/** Covers the whole app while it is locked. */
@Composable
fun AppLockScreen(viewModel: AppLockViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val canUseBiometric = remember { state.biometric && biometricAvailable(context) }
    val promptTitle = stringResource(R.string.feature_settings_lock_biometric_title)
    val usePin = stringResource(R.string.feature_settings_lock_use_pin)
    val showPrompt = {
        context.findActivity()?.let { activity -> showBiometricPrompt(activity, promptTitle, usePin, viewModel::biometricSucceeded) }
    }
    // Ask for the fingerprint straight away; the PIN pad stays underneath.
    LaunchedEffect(Unit) { if (canUseBiometric) showPrompt() }
    // Back leaves the app instead of reaching the content behind the lock.
    BackHandler { context.findActivity()?.moveTaskToBack(true) }

    AppLockContent(
        state = state,
        onDigit = viewModel::type,
        onBackspace = viewModel::backspace,
        onSubmit = viewModel::submit,
        onBiometric = if (canUseBiometric) ({ showPrompt(); Unit }) else null,
        onDeleteEverything = viewModel::deleteEverything,
    )
}

@Composable
fun AppLockContent(
    state: LockUiState,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    onBiometric: (() -> Unit)?,
    onDeleteEverything: () -> Unit,
) {
    var forgot by rememberSaveable { mutableStateOf(false) }
    var confirmWipe by rememberSaveable { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .testTag("app_lock"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(LpSpacing.m),
            modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(LpSpacing.l),
        ) {
            Icon(Icons.Outlined.Lock, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.feature_settings_lock_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                when {
                    state.waitSeconds > 0 -> stringResource(R.string.feature_settings_lock_wait, state.waitSeconds)
                    state.attemptsLeft != null ->
                        pluralStringResource(R.plurals.feature_settings_lock_wrong, state.attemptsLeft, state.attemptsLeft)
                    else -> stringResource(R.string.feature_settings_lock_enter_pin)
                },
                color = if (state.attemptsLeft != null || state.waitSeconds > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("lock_message"),
            )
            PinDots(state.digits)
            Spacer(Modifier.height(LpSpacing.s))
            val enabled = !state.checking && state.waitSeconds == 0L
            listOf("123", "456", "789").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.l)) {
                    row.forEach { digit -> PadKey(digit.toString(), enabled) { onDigit(digit) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.l), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                    if (onBiometric != null) {
                        IconButton(onClick = onBiometric, modifier = Modifier.size(72.dp).testTag("lock_biometric")) {
                            Icon(Icons.Outlined.Fingerprint, stringResource(R.string.feature_settings_lock_biometric_title), Modifier.size(32.dp))
                        }
                    }
                }
                PadKey("0", enabled) { onDigit('0') }
                Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                    IconButton(onClick = onBackspace, modifier = Modifier.size(72.dp).testTag("lock_backspace")) {
                        Icon(Icons.AutoMirrored.Outlined.Backspace, stringResource(R.string.feature_settings_lock_delete_digit))
                    }
                }
            }
            TextButton(
                onClick = onSubmit,
                enabled = enabled && state.digits >= PinPolicy.MIN_LENGTH,
                modifier = Modifier.testTag("lock_unlock"),
            ) { Text(stringResource(R.string.feature_settings_lock_unlock)) }
            TextButton(onClick = { forgot = true }) { Text(stringResource(R.string.feature_settings_lock_forgot)) }
        }
    }

    if (forgot) {
        AlertDialog(
            onDismissRequest = { forgot = false },
            title = { Text(stringResource(R.string.feature_settings_lock_forgot)) },
            text = { Text(stringResource(R.string.feature_settings_lock_forgot_body)) },
            confirmButton = {
                TextButton(onClick = { forgot = false; confirmWipe = true }) {
                    Text(stringResource(R.string.feature_settings_lock_forgot_reset), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { forgot = false }) { Text(stringResource(R.string.feature_settings_cancel)) } },
        )
    }
    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text(stringResource(R.string.feature_settings_delete_all_title)) },
            text = { Text(stringResource(R.string.feature_settings_delete_all_body)) },
            confirmButton = {
                TextButton(onClick = { confirmWipe = false; onDeleteEverything() }) {
                    Text(stringResource(R.string.feature_settings_delete_all_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text(stringResource(R.string.feature_settings_cancel)) } },
        )
    }
}

@Composable
private fun PinDots(count: Int) {
    val description = stringResource(R.string.feature_settings_lock_digits, count)
    Row(horizontalArrangement = Arrangement.spacedBy(LpSpacing.m), modifier = Modifier.height(16.dp).semantics { contentDescription = description }) {
        repeat(count) {
            Box(Modifier.size(14.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}

@Composable
private fun PadKey(label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(72.dp).testTag("lock_key_$label")) {
        Text(label, style = MaterialTheme.typography.headlineSmall)
    }
}

internal fun biometricAvailable(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

private fun showBiometricPrompt(activity: FragmentActivity, title: String, negative: String, onSuccess: () -> Unit) {
    val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        },
    )
    prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setNegativeButtonText(negative)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build(),
    )
}

internal fun Context.findActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return null
}
