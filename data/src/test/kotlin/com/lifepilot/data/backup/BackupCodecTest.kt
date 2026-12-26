package com.lifepilot.data.backup

import com.lifepilot.core.database.TableRows
import com.lifepilot.domain.repository.BackupError
import com.lifepilot.domain.repository.BackupException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

class BackupCodecTest {

    // Few rounds keep the test fast; the format and checks are the same.
    private val codec = BackupCodec(iterations = BackupCodec.MIN_ITERATIONS)

    private val payload = BackupPayload(
        schemaVersion = 5,
        exportedAtMillis = 1_700_000_000_000,
        appVersion = "0.5.0",
        tables = listOf(
            TableRows("tasks", listOf("id", "title", "goal_id"), listOf(listOf(1L, "Thesis – \"draft\" ✓", null))),
            TableRows("notes", listOf("id", "body"), emptyList()),
        ),
        preferences = mapOf("theme_mode" to "DARK", "focus_minutes" to 45, "dynamic_color" to false, "hidden_home_sections" to setOf("HABITS", "GOALS")),
    )

    private fun expectError(expected: BackupError, block: () -> Unit) {
        try {
            block()
            fail("expected $expected")
        } catch (e: BackupException) {
            assertEquals(expected, e.error)
        }
    }

    @Test
    fun plainBackupRoundTripsEveryValueType() {
        val bytes = codec.encode(payload.toJson(), password = null)
        assertFalse(codec.isEncrypted(bytes))
        assertEquals(payload, BackupPayload.fromJson(codec.decode(bytes, null)))
        // A plain backup is readable JSON.
        assertTrue(bytes.toString(Charsets.UTF_8).contains("\"format\":\"lifepilot-backup\""))
    }

    @Test
    fun encryptedBackupRoundTripsAndHidesTheData() {
        val bytes = codec.encode(payload.toJson(), "correct horse".toCharArray())
        assertTrue(codec.isEncrypted(bytes))
        assertFalse(bytes.toString(Charsets.UTF_8).contains("Thesis"))
        assertEquals(payload, BackupPayload.fromJson(codec.decode(bytes, "correct horse".toCharArray())))
    }

    @Test
    fun encryptingTwiceGivesDifferentFiles() {
        val a = codec.encode(payload.toJson(), "pw123456".toCharArray())
        val b = codec.encode(payload.toJson(), "pw123456".toCharArray())
        assertFalse(a.contentEquals(b)) // fresh salt and IV each time
    }

    @Test
    fun encryptedBackupNeedsTheRightPassword() {
        val bytes = codec.encode(payload.toJson(), "correct horse".toCharArray())
        expectError(BackupError.PASSWORD_NEEDED) { codec.decode(bytes, null) }
        expectError(BackupError.WRONG_PASSWORD) { codec.decode(bytes, "wrong horse".toCharArray()) }
    }

    @Test
    fun changedEncryptedDataOrHeaderIsRejected() {
        val bytes = codec.encode(payload.toJson(), "pw123456".toCharArray())
        val envelope = BackupCodec.json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
        val sealed = Base64.getDecoder().decode(envelope.getValue("payload").jsonPrimitive.content)
        sealed[sealed.size / 2] = (sealed[sealed.size / 2].toInt() xor 1).toByte()
        val tampered = JsonObject(envelope + ("payload" to JsonPrimitive(Base64.getEncoder().encodeToString(sealed))))
        expectError(BackupError.WRONG_PASSWORD) { codec.decode(tampered.toString().toByteArray(), "pw123456".toCharArray()) }
        // The salt is bound to the data as well.
        val otherSalt = JsonObject(envelope + ("salt" to JsonPrimitive(Base64.getEncoder().encodeToString(ByteArray(16)))))
        expectError(BackupError.WRONG_PASSWORD) { codec.decode(otherSalt.toString().toByteArray(), "pw123456".toCharArray()) }
    }

    @Test
    fun otherFilesAreNotBackups() {
        expectError(BackupError.NOT_A_BACKUP) { codec.decode("hello".toByteArray(), null) }
        expectError(BackupError.NOT_A_BACKUP) { codec.decode("{\"format\":\"something-else\",\"version\":1}".toByteArray(), null) }
        expectError(BackupError.NOT_A_BACKUP) { codec.decode(byteArrayOf(0x50, 0x4b, 0x03, 0x04), null) }
    }

    @Test
    fun newerFormatIsReportedAsTooNew() {
        expectError(BackupError.TOO_NEW) {
            codec.decode("{\"format\":\"lifepilot-backup\",\"version\":99,\"encrypted\":false,\"payload\":{}}".toByteArray(), null)
        }
    }

    @Test
    fun damagedPayloadIsInvalidData() {
        val noRows = "{\"schemaVersion\":5,\"database\":{\"tasks\":{\"columns\":[\"id\"]}}}"
        expectError(BackupError.INVALID_DATA) { BackupPayload.fromJson(BackupCodec.json.parseToJsonElement(noRows).jsonObject) }
        val objectCell = "{\"schemaVersion\":5,\"database\":{\"tasks\":{\"columns\":[\"id\"],\"rows\":[[{\"a\":1}]]}}}"
        expectError(BackupError.INVALID_DATA) { BackupPayload.fromJson(BackupCodec.json.parseToJsonElement(objectCell).jsonObject) }
        val hugeText = "{\"schemaVersion\":5,\"database\":{\"notes\":{\"columns\":[\"body\"],\"rows\":[[\"${"x".repeat(BackupPayload.MAX_TEXT + 1)}\"]]}}}"
        expectError(BackupError.INVALID_DATA) { BackupPayload.fromJson(BackupCodec.json.parseToJsonElement(hugeText).jsonObject) }
    }
}
