package io.github.zav.pdfbanao.core.data

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageNumberPlace
import io.github.zav.pdfbanao.core.model.PagePlace
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PageStamp
import io.github.zav.pdfbanao.core.pdf.PdfStamper
import java.io.File
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** "Write on copies" puts the same see-through words on every page (decision 039). */
@RunWith(AndroidJUnit4::class)
class StamperWriteOnCopiesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.cacheDir, "write-on-copies-test").apply { mkdirs() }
    private val stamper = FakeStamper()
    private val saver = FakeSaver()
    private val clock = Clock.fixed(Instant.parse("2026-12-02T10:30:00Z"), ZoneOffset.UTC)
    private val writeOnCopies = StamperWriteOnCopies(saver, stamper, clock)

    private val aadhaar = PdfDocumentInfo(
        id = 1,
        uri = "content://media/external_primary/file/1",
        name = "Aadhaar.pdf",
        sizeBytes = 100_000,
        pageCount = 2,
        createdAt = Instant.parse("2026-12-02T10:00:00Z"),
        isLocked = false,
    )

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    @Test
    fun theWordsGoAcrossEveryPageOfANewPdf() = runTest {
        val made = writeOnCopies.write(aadhaar, "केवल SBI KYC के लिए · 02-12-2026") {}

        assertEquals(aadhaar.uri, stamper.uri)
        assertEquals(listOf(0, 1), stamper.stamps.map { it.pageIndex })
        assertTrue(stamper.stamps.all { it.opacity == 0.45f })
        assertTrue(stamper.stamps.all { it.place == PagePlace.middle(0.85f, 0.85f) })
        // The words were drawn as a picture, one for both pages.
        assertEquals(1, stamper.stamps.map { it.picture }.toSet().size)
        assertTrue(stamper.pictureWidth > 0)
        assertEquals("Aadhaar_copy", saver.name)
        assertEquals("Aadhaar_copy.pdf", made.name)
        assertEquals(2, saver.made?.pageCount)
    }

    private class FakeStamper : PdfStamper {
        var uri: String? = null
        var stamps: List<PageStamp> = emptyList()
        var pictureWidth = 0

        override suspend fun stamp(
            uri: String,
            stamps: List<PageStamp>,
            output: OutputStream,
            workFolder: File,
            onProgress: (JobProgress) -> Unit,
        ) {
            this.uri = uri
            this.stamps = stamps
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(stamps.first().picture.path, options)
            pictureWidth = options.outWidth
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

    private inner class FakeSaver : NewPdfSaver {
        var name: String? = null
        var made: MadePdf? = null

        override suspend fun makeAndSave(
            name: String,
            make: suspend (workFolder: File) -> MadePdf,
        ): PdfDocumentInfo {
            this.name = name
            val work = File(folder, "work").apply { mkdirs() }
            made = make(work)
            return aadhaar.copy(id = 9, name = "$name.pdf")
        }

        override suspend fun makeAndSaveSeveral(
            names: List<String>,
            make: suspend (workFolder: File) -> List<MadePdf>,
        ): List<PdfDocumentInfo> = error("Not used by these tests")
    }
}
