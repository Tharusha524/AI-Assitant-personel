package com.lifepilot.core.documents

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lifepilot.domain.knowledge.DocumentKind
import com.lifepilot.domain.knowledge.DocumentReadError
import com.lifepilot.domain.knowledge.DocumentReadException
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class DocumentTextReaderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val reader = AndroidDocumentTextReader(context)
    private val dir = File(context.cacheDir, "doc-test").apply { mkdirs() }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun file(name: String, bytes: ByteArray): String = Uri.fromFile(File(dir, name).apply { writeBytes(bytes) }).toString()

    private suspend fun readError(uri: String): DocumentReadError = try {
        reader.read(uri)
        fail("expected an error")
        throw IllegalStateException()
    } catch (e: DocumentReadException) {
        e.error
    }

    @Test
    fun textInUtf8Utf16AndOldWindowsEncoding() = runTest {
        val sinhala = "මම ගෙදර යනවා"
        assertEquals(sinhala, reader.read(file("a.txt", sinhala.toByteArray())).pages.single())
        assertEquals("Hello", reader.read(file("b.txt", byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Hello".toByteArray(Charsets.UTF_16LE))).pages.single())
        // "café" in Windows-1252 is not valid UTF-8.
        assertEquals("café", decodeText(byteArrayOf(0x63, 0x61, 0x66, 0xE9.toByte())))
        val md = reader.read(file("Plan.md", "# Plan\n\nStep one".toByteArray()))
        assertEquals(DocumentKind.MARKDOWN, md.kind)
        assertEquals("Plan", md.title)
    }

    @Test
    fun wordFileKeepsParagraphs() = runTest {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>
            <w:p><w:r><w:t>First line</w:t></w:r></w:p>
            <w:p><w:r><w:t xml:space="preserve">Second </w:t></w:r><w:r><w:t>line</w:t></w:r></w:p>
            </w:body></w:document>"""
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("[Content_Types].xml")); z.write("<Types/>".toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("word/document.xml")); z.write(xml.toByteArray()); z.closeEntry()
            }
        }.toByteArray()
        val doc = reader.read(file("Report.docx", zip))
        assertEquals(DocumentKind.DOCX, doc.kind)
        assertEquals("First line\nSecond line\n", doc.pages.single())
        // No size from the file's source, so the bytes read are counted.
        assertEquals(zip.size.toLong(), doc.sizeBytes)
    }

    private fun pdf(pages: List<String>, password: String? = null): ByteArray {
        PDFBoxResourceLoader.init(context)
        return PDDocument().use { doc ->
            pages.forEach { text ->
                val page = PDPage()
                doc.addPage(page)
                if (text.isNotEmpty()) {
                    PDPageContentStream(doc, page).use { s ->
                        s.beginText(); s.setFont(PDType1Font.HELVETICA, 12f); s.newLineAtOffset(72f, 700f); s.showText(text); s.endText()
                    }
                }
            }
            if (password != null) doc.protect(StandardProtectionPolicy("owner", password, AccessPermission()).apply { encryptionKeyLength = 128 })
            ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
        }
    }

    @Test
    fun pdfIsReadPageByPage() = runTest {
        val bytes = pdf(listOf("Cells are the unit of life", "Photosynthesis needs light"))
        val doc = reader.read(file("Biology.pdf", bytes))
        assertEquals(bytes.size.toLong(), doc.sizeBytes)
        assertEquals(DocumentKind.PDF, doc.kind)
        assertTrue(doc.isPaged)
        assertEquals(2, doc.pages.size)
        assertTrue(doc.pages[0], doc.pages[0].contains("Cells are the unit of life"))
        assertTrue(doc.pages[1].contains("Photosynthesis"))
    }

    @Test
    fun scannedLockedAndUnknownFilesAreRefusedWithAReason() = runTest {
        assertEquals(DocumentReadError.NO_TEXT, readError(file("scan.pdf", pdf(listOf("", "")))))
        assertEquals(DocumentReadError.PASSWORD, readError(file("locked.pdf", pdf(listOf("Secret"), password = "1234"))))
        assertEquals(DocumentReadError.UNSUPPORTED, readError(file("photo.jpg", byteArrayOf(1, 2, 3))))
        assertEquals(DocumentReadError.UNREADABLE, readError(file("broken.pdf", "not a pdf".toByteArray())))
    }
}
