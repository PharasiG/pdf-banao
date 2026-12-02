package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageNumberPlace
import io.github.zav.pdfbanao.core.model.PagePlace
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.SignatureStroke
import io.github.zav.pdfbanao.core.pdf.PageStamp
import io.github.zav.pdfbanao.core.pdf.PdfStamper
import java.io.File
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** "Sign a PDF" puts the saved signature on the chosen page (decision 038). */
class StamperSignPdfTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val stamper = FakeStamper()
    private val saver = FakeSaver()
    private val signatures = FakeSignatures()
    private val clock = Clock.fixed(Instant.parse("2026-12-02T10:30:00Z"), ZoneOffset.UTC)
    private val signPdf = StamperSignPdf(saver, stamper, signatures, clock)

    private val bills = PdfDocumentInfo(
        id = 1,
        uri = "content://media/external_primary/file/1",
        name = "Offer letter.pdf",
        sizeBytes = 100_000,
        pageCount = 3,
        createdAt = Instant.parse("2026-12-02T10:00:00Z"),
        isLocked = false,
    )
    private val place = PagePlace(0.6f, 0.8f, 0.3f, 0.1f)

    @Test
    fun theSignatureGoesOnTheChosenPageOfANewPdf() = runTest {
        val signature = folder.newFile("signature.png")
        signatures.signature.value = SavedSignature(signature, 300, 100, savedAt = 1)

        val signed = signPdf.sign(bills, pageIndex = 2, place = place) {}

        assertEquals(bills.uri, stamper.uri)
        assertEquals(listOf(PageStamp(2, signature, place)), stamper.stamps)
        assertEquals("Offer letter_signed", saver.name)
        assertEquals(3, saver.made?.pageCount)
        assertEquals("Offer letter_signed.pdf", signed.name)
        assertTrue(saver.made!!.file.length() > 0)
    }

    @Test
    fun withoutASignatureNothingIsMade() = runTest {
        val error = runCatching { signPdf.sign(bills, 0, place) {} }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertNull(saver.name)
    }

    private class FakeStamper : PdfStamper {
        var uri: String? = null
        var stamps: List<PageStamp> = emptyList()

        override suspend fun stamp(
            uri: String,
            stamps: List<PageStamp>,
            output: OutputStream,
            workFolder: File,
            onProgress: (JobProgress) -> Unit,
        ) {
            this.uri = uri
            this.stamps = stamps
            output.write("%PDF".toByteArray())
        }

        override suspend fun numberPages(
            uri: String,
            place: PageNumberPlace,
            output: OutputStream,
            workFolder: File,
            onProgress: (JobProgress) -> Unit,
        ) = error("Not used by these tests")
    }

    private class FakeSignatures : SignatureStore {
        override val signature = MutableStateFlow<SavedSignature?>(null)

        override suspend fun save(
            strokes: List<SignatureStroke>,
            inkWidth: Float,
        ) = error("Not used by these tests")

        override suspend fun delete() = error("Not used by these tests")
    }

    private inner class FakeSaver : NewPdfSaver {
        var name: String? = null
        var made: MadePdf? = null

        override suspend fun makeAndSave(
            name: String,
            make: suspend (workFolder: File) -> MadePdf,
        ): PdfDocumentInfo {
            this.name = name
            val result = make(folder.newFolder())
            made = result
            return bills.copy(id = 9, name = "$name.pdf")
        }

        override suspend fun makeAndSaveSeveral(
            names: List<String>,
            make: suspend (workFolder: File) -> List<MadePdf>,
        ): List<PdfDocumentInfo> = error("Not used by these tests")
    }
}
