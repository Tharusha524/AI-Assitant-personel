package com.lifepilot.data.backup

import com.lifepilot.core.database.TableRows
import com.lifepilot.domain.repository.BackupError
import com.lifepilot.domain.repository.BackupException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The outer layer of a backup file (see docs/BACKUP_FORMAT.md). A plain backup holds the
 * payload as JSON; an encrypted one holds it AES-256-GCM encrypted with a key derived from the
 * password by PBKDF2-HMAC-SHA256. Only the platform's standard algorithms are used.
 */
internal class BackupCodec(
    private val iterations: Int = DEFAULT_ITERATIONS,
    private val random: SecureRandom = SecureRandom(),
) {

    fun encode(payload: JsonObject, password: CharArray?): ByteArray {
        val envelope = if (password == null) {
            buildJsonObject {
                put("format", FORMAT)
                put("version", VERSION)
                put("encrypted", false)
                put("payload", payload)
            }
        } else {
            val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
            val iv = ByteArray(IV_BYTES).also(random::nextBytes)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(header(iterations, salt))
            val sealed = cipher.doFinal(json.encodeToString(JsonObject.serializer(), payload).toByteArray(Charsets.UTF_8))
            buildJsonObject {
                put("format", FORMAT)
                put("version", VERSION)
                put("encrypted", true)
                put("cipher", "AES-256-GCM")
                put("kdf", KDF)
                put("iterations", iterations)
                put("salt", b64(salt))
                put("iv", b64(iv))
                put("payload", b64(sealed))
            }
        }
        return json.encodeToString(JsonObject.serializer(), envelope).toByteArray(Charsets.UTF_8)
    }

    /** True when [bytes] is an encrypted backup (so a password must be asked for). */
    fun isEncrypted(bytes: ByteArray): Boolean = envelope(bytes).bool("encrypted")

    fun decode(bytes: ByteArray, password: CharArray?): JsonObject {
        val envelope = envelope(bytes)
        if (!envelope.bool("encrypted")) {
            return envelope["payload"] as? JsonObject ?: throw BackupException(BackupError.NOT_A_BACKUP)
        }
        if (password == null) throw BackupException(BackupError.PASSWORD_NEEDED)
        try {
            val rounds = envelope.int("iterations")
            if (envelope.string("kdf") != KDF || rounds !in MIN_ITERATIONS..MAX_ITERATIONS) {
                throw BackupException(BackupError.NOT_A_BACKUP)
            }
            val salt = unb64(envelope.string("salt"))
            val iv = unb64(envelope.string("iv"))
            if (salt.size != SALT_BYTES || iv.size != IV_BYTES) throw BackupException(BackupError.NOT_A_BACKUP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, rounds), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(header(rounds, salt))
            val plain = try {
                cipher.doFinal(unb64(envelope.string("payload")))
            } catch (e: AEADBadTagException) {
                // GCM cannot tell a wrong password from a changed file: both fail the tag check.
                throw BackupException(BackupError.WRONG_PASSWORD, e)
            }
            return json.parseToJsonElement(plain.toString(Charsets.UTF_8)).jsonObject
        } catch (e: BackupException) {
            throw e
        } catch (e: GeneralSecurityException) {
            throw BackupException(BackupError.WRONG_PASSWORD, e)
        } catch (e: IllegalArgumentException) {
            throw BackupException(BackupError.NOT_A_BACKUP, e)
        }
    }

    private fun envelope(bytes: ByteArray): JsonObject {
        val root = try {
            json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
        } catch (e: IllegalArgumentException) {
            throw BackupException(BackupError.NOT_A_BACKUP, e)
        } ?: throw BackupException(BackupError.NOT_A_BACKUP)
        if ((root["format"] as? JsonPrimitive)?.content != FORMAT) throw BackupException(BackupError.NOT_A_BACKUP)
        val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: throw BackupException(BackupError.NOT_A_BACKUP)
        if (version > VERSION) throw BackupException(BackupError.TOO_NEW)
        return root
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, rounds: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, rounds, KEY_BITS)
        try {
            val key = SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
            return SecretKeySpec(key, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    /** The settings that went into the key, authenticated with the data so none can be swapped. */
    private fun header(rounds: Int, salt: ByteArray) = "$FORMAT|$VERSION|$KDF|$rounds|${b64(salt)}".toByteArray(Charsets.UTF_8)

    private fun JsonObject.bool(name: String) =
        (this[name] as? JsonPrimitive)?.booleanOrNull ?: throw BackupException(BackupError.NOT_A_BACKUP)

    private fun JsonObject.int(name: String) =
        (this[name] as? JsonPrimitive)?.intOrNull ?: throw BackupException(BackupError.NOT_A_BACKUP)

    private fun JsonObject.string(name: String) =
        (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: throw BackupException(BackupError.NOT_A_BACKUP)

    companion object {
        const val FORMAT = "lifepilot-backup"
        const val VERSION = 1
        const val KDF = "PBKDF2WithHmacSHA256"

        /**
         * About 2 s on a budget phone (Galaxy A21s): Android's PBKDF2 runs in Java, at about
         * 20 ms per 1,000 rounds there. The count is stored in each file, so it can be raised later.
         */
        const val DEFAULT_ITERATIONS = 100_000
        const val MIN_ITERATIONS = 10_000
        const val MAX_ITERATIONS = 5_000_000
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_BITS = 256
        private const val TAG_BITS = 128
        private const val SALT_BYTES = 16
        private const val IV_BYTES = 12

        val json = Json { prettyPrint = false }

        private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
        private fun unb64(text: String): ByteArray = Base64.getDecoder().decode(text)
    }
}

/** The inner, readable part of a backup: database rows and settings. */
internal data class BackupPayload(
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val appVersion: String?,
    val tables: List<TableRows>,
    /** Values are Boolean, Int, String or Set<String>. */
    val preferences: Map<String, Any>,
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("schemaVersion", schemaVersion)
        put("exportedAt", exportedAtMillis)
        appVersion?.let { put("appVersion", it) }
        put(
            "database",
            JsonObject(
                tables.associate { table ->
                    table.name to buildJsonObject {
                        put("columns", JsonArray(table.columns.map(::JsonPrimitive)))
                        put("rows", JsonArray(table.rows.map { row -> JsonArray(row.map(::cell)) }))
                    }
                },
            ),
        )
        put("preferences", JsonObject(preferences.mapValues { (_, value) -> setting(value) }))
    }

    companion object {
        /** Longest text value accepted from a backup (the app's own limits are far lower). */
        const val MAX_TEXT = 100_000

        fun fromJson(root: JsonObject): BackupPayload = try {
            val database = root["database"]?.jsonObject ?: throw BackupException(BackupError.NOT_A_BACKUP)
            BackupPayload(
                schemaVersion = root.getValue("schemaVersion").jsonPrimitive.intOrNull ?: throw BackupException(BackupError.NOT_A_BACKUP),
                exportedAtMillis = root["exportedAt"]?.jsonPrimitive?.longOrNull ?: 0L,
                appVersion = (root["appVersion"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
                tables = database.map { (name, element) ->
                    val table = element.jsonObject
                    val columns = (table.getValue("columns") as JsonArray).map { it.jsonPrimitive.content }
                    val rows = (table.getValue("rows") as JsonArray).map { row -> (row as JsonArray).map(::uncell) }
                    TableRows(name, columns, rows)
                },
                preferences = (root["preferences"] as? JsonObject).orEmpty().mapNotNull { (key, value) ->
                    unsetting(value)?.let { key to it }
                }.toMap(),
            )
        } catch (e: BackupException) {
            throw e
        } catch (e: RuntimeException) {
            // Missing keys, wrong JSON types, numbers too large: all mean a damaged file.
            throw BackupException(BackupError.INVALID_DATA, e)
        }

        private fun cell(value: Any?): JsonElement = when (value) {
            null -> JsonNull
            is Long -> JsonPrimitive(value)
            is Double -> JsonPrimitive(value)
            is String -> JsonPrimitive(value)
            else -> throw IllegalArgumentException("Unsupported value ${value::class}")
        }

        private fun uncell(element: JsonElement): Any? {
            if (element is JsonNull) return null
            val p = element as? JsonPrimitive ?: throw BackupException(BackupError.INVALID_DATA)
            if (p.isString) {
                if (p.content.length > MAX_TEXT) throw BackupException(BackupError.INVALID_DATA)
                return p.content
            }
            return p.longOrNull ?: p.doubleOrNull ?: p.booleanOrNull?.let { if (it) 1L else 0L }
                ?: throw BackupException(BackupError.INVALID_DATA)
        }

        private fun setting(value: Any): JsonElement = when (value) {
            is Boolean -> JsonPrimitive(value)
            is Int -> JsonPrimitive(value)
            is String -> JsonPrimitive(value)
            is Set<*> -> JsonArray(value.map { JsonPrimitive(it as String) })
            else -> throw IllegalArgumentException("Unsupported setting ${value::class}")
        }

        private fun unsetting(element: JsonElement): Any? = when (element) {
            is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.toSet()
            is JsonPrimitive -> when {
                element.isString -> element.content
                element.booleanOrNull != null -> element.booleanOrNull
                else -> element.intOrNull
            }
            else -> null
        }
    }
}
