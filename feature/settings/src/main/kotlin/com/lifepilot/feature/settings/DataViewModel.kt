package com.lifepilot.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.notifications.DataReplacement
import com.lifepilot.domain.repository.BackupError
import com.lifepilot.domain.repository.BackupException
import com.lifepilot.domain.repository.BackupInfo
import com.lifepilot.domain.repository.BackupRepository
import com.lifepilot.domain.repository.OpenedBackup
import com.lifepilot.feature.settings.lock.AppLockController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.format.DateTimeFormatter
import javax.inject.Inject

sealed interface DataStep {
    data object Idle : DataStep
    data class Working(val kind: Work) : DataStep

    /** The chosen backup is encrypted: ask for its password. [wrong] after a failed try. */
    data class NeedPassword(val uri: Uri, val wrong: Boolean = false) : DataStep

    /** The backup was read and checked: ask before replacing everything. */
    data class ConfirmRestore(val info: BackupInfo) : DataStep
}

enum class Work { EXPORT, OPEN, RESTORE, DELETE }

enum class DataMessage { EXPORTED, RESTORED, DELETED, EXPORT_FAILED, READ_FAILED, NOT_A_BACKUP, TOO_NEW, INVALID }

@HiltViewModel
class DataViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val backups: BackupRepository,
    private val replacement: DataReplacement,
    private val time: TimeSource,
    private val lock: AppLockController,
) : ViewModel() {

    private val _step = MutableStateFlow<DataStep>(DataStep.Idle)
    val step: StateFlow<DataStep> = _step.asStateFlow()

    private val _messages = Channel<DataMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    /** Kept only in memory between the preview and the restore. */
    private var opened: OpenedBackup? = null

    /** The file picker is the app's own screen: coming back from it must not lock. */
    fun beforePicker() = lock.skipNextLock()

    fun suggestedFileName(): String = "lifepilot-backup-${time.today().format(DateTimeFormatter.ISO_LOCAL_DATE)}.json"

    fun export(uri: Uri, password: String?) = work(Work.EXPORT) {
        try {
            val bytes = backups.export(password?.toCharArray())
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: throw IOException("No stream")
            }
            _messages.send(DataMessage.EXPORTED)
        } catch (e: IOException) {
            _messages.send(DataMessage.EXPORT_FAILED)
        } catch (e: SecurityException) {
            _messages.send(DataMessage.EXPORT_FAILED)
        }
    }

    fun open(uri: Uri, password: String? = null) = work(Work.OPEN) {
        val bytes = try {
            readLimited(uri)
        } catch (e: IOException) {
            _messages.send(DataMessage.READ_FAILED); return@work
        } catch (e: SecurityException) {
            _messages.send(DataMessage.READ_FAILED); return@work
        }
        try {
            val backup = backups.open(bytes, password?.toCharArray())
            opened = backup
            _step.value = DataStep.ConfirmRestore(backup.info)
        } catch (e: BackupException) {
            when (e.error) {
                BackupError.PASSWORD_NEEDED -> _step.value = DataStep.NeedPassword(uri)
                BackupError.WRONG_PASSWORD -> _step.value = DataStep.NeedPassword(uri, wrong = true)
                BackupError.NOT_A_BACKUP -> _messages.send(DataMessage.NOT_A_BACKUP)
                BackupError.TOO_NEW -> _messages.send(DataMessage.TOO_NEW)
                BackupError.INVALID_DATA -> _messages.send(DataMessage.INVALID)
            }
        }
    }

    fun restore() {
        val backup = opened ?: return
        work(Work.RESTORE) {
            try {
                replacement.beforeReplacing()
                backups.restore(backup)
                _messages.send(DataMessage.RESTORED)
            } catch (e: BackupException) {
                _messages.send(DataMessage.INVALID)
            } finally {
                opened = null
                replacement.afterReplacing(clearNotifications = true)
            }
        }
    }

    fun deleteAll() = work(Work.DELETE) {
        replacement.beforeReplacing()
        backups.deleteAllData()
        replacement.afterReplacing(clearNotifications = true)
        _messages.send(DataMessage.DELETED)
    }

    fun cancel() {
        opened = null
        _step.value = DataStep.Idle
    }

    private fun work(kind: Work, block: suspend () -> Unit) {
        if (_step.value is DataStep.Working) return
        _step.value = DataStep.Working(kind)
        viewModelScope.launch {
            try {
                block()
            } finally {
                _step.update { if (it is DataStep.Working) DataStep.Idle else it }
            }
        }
    }

    private suspend fun readLimited(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri) ?: throw IOException("No stream")
        stream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                // Larger than any real backup: stop reading instead of filling memory.
                if (out.size() > MAX_BYTES) break
            }
            out.toByteArray()
        }
    }

    private companion object {
        const val MAX_BYTES = 64 * 1024 * 1024
    }
}
