package com.lifepilot.core.database

import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** One table's rows, column by column, as stored (INTEGER as Long, TEXT as String, REAL as Double). */
data class TableRows(val name: String, val columns: List<String>, val rows: List<List<Any?>>)

/** The data inside a backup breaks the schema: unknown table or column, a missing link, a bad value. */
class SnapshotRejectedException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

/**
 * Reads and replaces every user table at once, for backup and restore. It works from the live
 * schema, so a new table is included without changing this class.
 */
@Singleton
class DatabaseSnapshot @Inject constructor(private val database: LifePilotDatabase) {

    private val db: SupportSQLiteDatabase get() = database.openHelper.writableDatabase

    val schemaVersion: Int get() = db.version

    suspend fun read(): List<TableRows> = withContext(Dispatchers.IO) {
        val result = mutableListOf<TableRows>()
        database.runInTransaction {
            for (table in userTables()) {
                db.query("SELECT * FROM `$table` ORDER BY rowid").use { c ->
                    val columns = c.columnNames.toList()
                    val rows = buildList { while (c.moveToNext()) add(columns.indices.map { c.value(it) }) }
                    result += TableRows(table, columns, rows)
                }
            }
        }
        result
    }

    /**
     * Deletes everything and inserts [tables], in one transaction: on any error nothing changes.
     * Tables not in [tables] end up empty. Throws [SnapshotRejectedException].
     */
    suspend fun replace(tables: List<TableRows>) = withContext(Dispatchers.IO) {
        val known = userTables()
        for (table in tables) {
            if (table.name !in known) throw SnapshotRejectedException("Unknown table ${table.name}")
            val columns = columnsOf(table.name)
            table.columns.firstOrNull { it !in columns }?.let { throw SnapshotRejectedException("Unknown column ${table.name}.$it") }
            if (table.rows.any { it.size != table.columns.size }) throw SnapshotRejectedException("Bad row in ${table.name}")
        }
        try {
            database.runInTransaction {
                // Links are checked once, at the end, so the order of the inserts does not matter.
                db.execSQL("PRAGMA defer_foreign_keys = ON")
                deleteAll(known)
                for (table in tables) {
                    if (table.rows.isEmpty()) continue
                    val sql = "INSERT INTO `${table.name}` (${table.columns.joinToString { "`$it`" }}) " +
                        "VALUES (${table.columns.joinToString { "?" }})"
                    for (row in table.rows) db.execSQL(sql, row.toTypedArray())
                }
                db.query("PRAGMA foreign_key_check").use { c ->
                    if (c.moveToFirst()) throw SnapshotRejectedException("Missing link from ${c.getString(0)} to ${c.getString(2)}")
                }
            }
        } catch (e: SnapshotRejectedException) {
            throw e
        } catch (e: android.database.SQLException) {
            throw SnapshotRejectedException(e.message ?: "Database rejected the data", e)
        }
    }

    /** Deletes every row of every table, as if newly installed. */
    suspend fun clear() = withContext(Dispatchers.IO) {
        database.runInTransaction {
            db.execSQL("PRAGMA defer_foreign_keys = ON")
            deleteAll(userTables())
        }
    }

    private fun deleteAll(tables: List<String>) {
        for (table in tables) db.execSQL("DELETE FROM `$table`")
        // New ids start from 1 again; restored rows keep their own ids.
        if (hasTable("sqlite_sequence")) db.execSQL("DELETE FROM sqlite_sequence")
    }

    private fun userTables(): List<String> = db.query(
        "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' " +
            "AND name NOT IN ('android_metadata', 'room_master_table') ORDER BY name",
    ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    private fun hasTable(name: String): Boolean =
        db.query("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", arrayOf(name)).use { it.moveToFirst() }

    private fun columnsOf(table: String): Set<String> =
        db.query("PRAGMA table_info(`$table`)").use { c ->
            val nameIndex = c.getColumnIndexOrThrow("name")
            buildSet { while (c.moveToNext()) add(c.getString(nameIndex)) }
        }

    private fun Cursor.value(i: Int): Any? = when (getType(i)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> getLong(i)
        Cursor.FIELD_TYPE_FLOAT -> getDouble(i)
        Cursor.FIELD_TYPE_STRING -> getString(i)
        else -> throw IllegalStateException("Unexpected binary value in column ${getColumnName(i)}")
    }
}
