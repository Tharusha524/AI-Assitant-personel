package com.lifepilot.domain.repository

/** What a backup file holds, shown before restoring it. */
data class BackupInfo(
    val encrypted: Boolean,
    val exportedAtMillis: Long?,
    val appVersion: String?,
    val counts: Map<String, Int>,
)

enum class BackupError {
    /** Not a LifePilot backup, or damaged. */
    NOT_A_BACKUP,

    /** Made by a newer version of the app. */
    TOO_NEW,

    /** The file is encrypted and no password was given. */
    PASSWORD_NEEDED,

    /** Wrong password, or the encrypted file was changed. */
    WRONG_PASSWORD,

    /** The data inside breaks the app's rules (for example a task pointing to a missing category). */
    INVALID_DATA,
}

class BackupException(val error: BackupError, cause: Throwable? = null) : Exception(error.name, cause)

/** A backup that was read, decrypted and checked, ready to restore. */
abstract class OpenedBackup {
    abstract val info: BackupInfo
}

/**
 * Backup, restore and "delete all data". Everything stays on the phone; the user chooses where
 * the file goes (the app never uploads it).
 */
interface BackupRepository {
    /** The whole database and settings as a backup file. With a password, it is encrypted. */
    suspend fun export(password: CharArray?): ByteArray

    /**
     * Reads, decrypts and checks a backup without changing anything, so it can be shown before
     * restoring. Throws [BackupException].
     */
    suspend fun open(bytes: ByteArray, password: CharArray?): OpenedBackup

    /** Replaces all data with the backup: on any error nothing changes. Throws [BackupException]. */
    suspend fun restore(backup: OpenedBackup)

    /** Deletes every task, goal, habit, project, note and setting, as if newly installed. */
    suspend fun deleteAllData()
}
