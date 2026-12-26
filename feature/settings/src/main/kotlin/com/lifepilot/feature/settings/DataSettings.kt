package com.lifepilot.feature.settings

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifepilot.core.designsystem.theme.LpSpacing
import com.lifepilot.core.designsystem.util.currentLocale
import com.lifepilot.core.designsystem.util.formatLongDate
import com.lifepilot.domain.repository.BackupInfo
import java.time.Instant
import java.time.ZoneId

/** Shortest password accepted for an encrypted backup. */
private const val MIN_PASSWORD = 8

/**
 * Backup, restore and delete all data. The file goes where the user picks (the system file
 * picker); LifePilot itself never uploads it.
 */
@Composable
fun DataSettingsRows(viewModel: DataViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val step by viewModel.step.collectAsStateWithLifecycle()
    var askExport by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // Held only while the file picker is open; never saved.
    var pendingPassword by rememberSaveable { mutableStateOf<String?>(null) }

    val messages = mapOf(
        DataMessage.EXPORTED to stringResource(R.string.feature_settings_backup_saved),
        DataMessage.RESTORED to stringResource(R.string.feature_settings_restore_done),
        DataMessage.DELETED to stringResource(R.string.feature_settings_delete_done),
        DataMessage.EXPORT_FAILED to stringResource(R.string.feature_settings_backup_failed),
        DataMessage.READ_FAILED to stringResource(R.string.feature_settings_restore_read_failed),
        DataMessage.NOT_A_BACKUP to stringResource(R.string.feature_settings_restore_not_backup),
        DataMessage.TOO_NEW to stringResource(R.string.feature_settings_restore_too_new),
        DataMessage.INVALID to stringResource(R.string.feature_settings_restore_invalid),
    )
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { Toast.makeText(context, messages.getValue(it), Toast.LENGTH_LONG).show() }
    }

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        val password = pendingPassword
        pendingPassword = null
        if (uri != null) viewModel.export(uri, password)
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.open(uri)
    }

    Column {
        DataRow(
            icon = { Icon(Icons.Outlined.SaveAlt, null) },
            title = stringResource(R.string.feature_settings_backup),
            description = stringResource(R.string.feature_settings_backup_desc),
            tag = "data_backup",
            onClick = { askExport = true },
        )
        DataRow(
            icon = { Icon(Icons.Outlined.Restore, null) },
            title = stringResource(R.string.feature_settings_restore),
            description = stringResource(R.string.feature_settings_restore_desc),
            tag = "data_restore",
            onClick = {
                viewModel.beforePicker()
                openFile.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
            },
        )
        DataRow(
            icon = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
            title = stringResource(R.string.feature_settings_delete_all),
            description = stringResource(R.string.feature_settings_delete_all_desc),
            tag = "data_delete_all",
            onClick = { confirmDelete = true },
        )
    }

    if (askExport) {
        ExportDialog(
            onDismiss = { askExport = false },
            onContinue = { password ->
                askExport = false
                pendingPassword = password
                viewModel.beforePicker()
                createFile.launch(viewModel.suggestedFileName())
            },
        )
    }

    when (val current = step) {
        DataStep.Idle -> Unit
        is DataStep.Working -> WorkingDialog(current.kind)
        is DataStep.NeedPassword -> PasswordDialog(
            wrong = current.wrong,
            onDismiss = viewModel::cancel,
            onUnlock = { viewModel.open(current.uri, it) },
        )
        is DataStep.ConfirmRestore -> RestoreDialog(current.info, onDismiss = viewModel::cancel, onRestore = viewModel::restore)
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.feature_settings_delete_all_title)) },
            text = { Text(stringResource(R.string.feature_settings_delete_all_body)) },
            confirmButton = {
                TextButton(
                    onClick = { confirmDelete = false; viewModel.deleteAll() },
                    modifier = Modifier.testTag("data_delete_confirm"),
                ) { Text(stringResource(R.string.feature_settings_delete_all_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.feature_settings_cancel)) } },
        )
    }
}

@Composable
private fun DataRow(icon: @Composable () -> Unit, title: String, description: String, tag: String, onClick: () -> Unit) {
    ListItem(
        leadingContent = icon,
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.clickable(onClick = onClick).testTag(tag),
    )
}

@Composable
private fun ExportDialog(onDismiss: () -> Unit, onContinue: (String?) -> Unit) {
    var encrypt by rememberSaveable { mutableStateOf(false) }
    var password by rememberSaveable { mutableStateOf("") }
    var repeat by rememberSaveable { mutableStateOf("") }
    val tooShort = password.length < MIN_PASSWORD
    val mismatch = repeat.isNotEmpty() && repeat != password
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_settings_backup)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                Text(stringResource(R.string.feature_settings_backup_explain))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.toggleable(value = encrypt, role = Role.Switch, onValueChange = { encrypt = it }),
                ) {
                    Text(stringResource(R.string.feature_settings_backup_encrypt), Modifier.weight(1f))
                    Switch(checked = encrypt, onCheckedChange = null, modifier = Modifier.testTag("backup_encrypt"))
                }
                if (encrypt) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it.take(128) },
                        label = { Text(stringResource(R.string.feature_settings_password)) },
                        supportingText = { Text(stringResource(R.string.feature_settings_password_rule, MIN_PASSWORD)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("backup_password"),
                    )
                    OutlinedTextField(
                        value = repeat,
                        onValueChange = { repeat = it.take(128) },
                        label = { Text(stringResource(R.string.feature_settings_password_repeat)) },
                        isError = mismatch,
                        supportingText = if (mismatch) { { Text(stringResource(R.string.feature_settings_password_mismatch)) } } else null,
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("backup_password_repeat"),
                    )
                    Text(
                        stringResource(R.string.feature_settings_password_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onContinue(if (encrypt) password else null) },
                enabled = !encrypt || (!tooShort && repeat == password),
                modifier = Modifier.testTag("backup_continue"),
            ) { Text(stringResource(R.string.feature_settings_backup_choose_place)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_settings_cancel)) } },
    )
}

@Composable
private fun PasswordDialog(wrong: Boolean, onDismiss: () -> Unit, onUnlock: (String) -> Unit) {
    var password by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_settings_restore_password_title)) },
        text = {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it.take(128) },
                label = { Text(stringResource(R.string.feature_settings_password)) },
                isError = wrong,
                supportingText = if (wrong) { { Text(stringResource(R.string.feature_settings_restore_wrong_password)) } } else null,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().testTag("restore_password"),
            )
        },
        confirmButton = {
            TextButton(onClick = { onUnlock(password) }, enabled = password.isNotEmpty(), modifier = Modifier.testTag("restore_unlock")) {
                Text(stringResource(R.string.feature_settings_restore_unlock))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_settings_cancel)) } },
    )
}

@Composable
private fun RestoreDialog(info: BackupInfo, onDismiss: () -> Unit, onRestore: () -> Unit) {
    val locale = currentLocale()
    val count = { table: String -> info.counts[table] ?: 0 }
    val date = info.exportedAtMillis?.let { formatLongDate(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate(), locale) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_settings_restore_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LpSpacing.s)) {
                date?.let { Text(stringResource(R.string.feature_settings_restore_from, it)) }
                Text(
                    listOf(
                        pluralStringResource(R.plurals.feature_settings_count_tasks, count("tasks"), count("tasks")),
                        pluralStringResource(R.plurals.feature_settings_count_projects, count("projects"), count("projects")),
                        pluralStringResource(R.plurals.feature_settings_count_notes, count("notes"), count("notes")),
                        pluralStringResource(R.plurals.feature_settings_count_goals, count("goals"), count("goals")),
                        pluralStringResource(R.plurals.feature_settings_count_habits, count("habits"), count("habits")),
                    ).joinToString(" · "),
                    modifier = Modifier.testTag("restore_summary"),
                )
                Text(stringResource(R.string.feature_settings_restore_warning), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = onRestore, modifier = Modifier.testTag("restore_confirm")) {
                Text(stringResource(R.string.feature_settings_restore_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_settings_cancel)) } },
    )
}

@Composable
private fun WorkingDialog(kind: Work) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LpSpacing.l)) {
                CircularProgressIndicator()
                Text(
                    stringResource(
                        when (kind) {
                            Work.EXPORT -> R.string.feature_settings_working_export
                            Work.OPEN -> R.string.feature_settings_working_open
                            Work.RESTORE -> R.string.feature_settings_working_restore
                            Work.DELETE -> R.string.feature_settings_working_delete
                        },
                    ),
                )
            }
        },
        confirmButton = {},
    )
}
