package com.lifepilot.data.backup

import android.content.Context
import com.lifepilot.core.common.TimeSource
import com.lifepilot.core.database.DatabaseSnapshot
import com.lifepilot.core.database.SnapshotRejectedException
import com.lifepilot.core.datastore.UserPreferencesDataSource
import com.lifepilot.domain.knowledge.MeaningIndex
import com.lifepilot.domain.repository.AppLockRepository
import com.lifepilot.domain.repository.BackupError
import com.lifepilot.domain.repository.BackupException
import com.lifepilot.domain.repository.BackupInfo
import com.lifepilot.domain.repository.BackupRepository
import com.lifepilot.domain.repository.OpenedBackup
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal class DefaultBackupRepository @Inject constructor(
    private val database: DatabaseSnapshot,
    private val preferences: UserPreferencesDataSource,
    private val time: TimeSource,
    @param:ApplicationContext private val context: Context,
    private val appLock: AppLockRepository,
    private val meaning: MeaningIndex,
) : BackupRepository {

    private val codec = BackupCodec()

    override suspend fun export(password: CharArray?): ByteArray {
        val payload = BackupPayload(
            schemaVersion = database.schemaVersion,
            exportedAtMillis = time.now().toEpochMilli(),
            appVersion = appVersion(),
            tables = database.read(),
            preferences = preferences.snapshot(),
        )
        // Key derivation and encryption are CPU work.
        return withContext(Dispatchers.Default) { codec.encode(payload.toJson(), password) }
    }

    override suspend fun open(bytes: ByteArray, password: CharArray?): OpenedBackup {
        val payload = read(bytes, password)
        return Opened(payload.info(codec.isEncrypted(bytes)), payload)
    }

    override suspend fun restore(backup: OpenedBackup) {
        val payload = (backup as Opened).payload
        try {
            database.replace(payload.tables)
        } catch (e: SnapshotRejectedException) {
            throw BackupException(BackupError.INVALID_DATA, e)
        }
        // Settings go last: if the data is refused, the settings stay as they were too.
        preferences.replaceAll(payload.preferences)
    }

    private class Opened(override val info: BackupInfo, val payload: BackupPayload) : OpenedBackup()

    override suspend fun deleteAllData() {
        database.clear()
        preferences.clear()
        meaning.clear()
        appLock.disable()
    }

    private suspend fun read(bytes: ByteArray, password: CharArray?): BackupPayload {
        if (bytes.size > MAX_FILE_BYTES) throw BackupException(BackupError.NOT_A_BACKUP)
        val payload = withContext(Dispatchers.Default) { BackupPayload.fromJson(codec.decode(bytes, password)) }
        val current = database.schemaVersion
        if (payload.schemaVersion > current) throw BackupException(BackupError.TOO_NEW)
        // Backups exist since schema 5; every change since then only adds tables and columns
        // with defaults, so an older backup still fits. A future breaking change must convert here.
        if (payload.schemaVersion < FIRST_BACKUP_SCHEMA) throw BackupException(BackupError.NOT_A_BACKUP)
        return payload
    }

    private fun BackupPayload.info(encrypted: Boolean) = BackupInfo(
        encrypted = encrypted,
        exportedAtMillis = exportedAtMillis.takeIf { it > 0 },
        appVersion = appVersion,
        counts = tables.associate { it.name to it.rows.size },
    )

    @Suppress("DEPRECATION")
    private fun appVersion(): String? =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()

    companion object {
        const val FIRST_BACKUP_SCHEMA = 5
        const val MAX_FILE_BYTES = 64 * 1024 * 1024
    }
}
