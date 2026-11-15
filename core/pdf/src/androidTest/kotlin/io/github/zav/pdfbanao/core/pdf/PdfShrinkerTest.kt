package io.github.zav.pdfbanao.core.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.core.graphics.scale
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageEncoding
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.DeflaterOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Making real PDFs smaller (PRD F11): PDFs with photos and text, made here with PdfBox. The photos
 * are the sample photo made big, like a phone camera's or a scanner's.
 */
@RunWith(AndroidJUnit4::class)
class PdfShrinkerTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val shrinker = PdfBoxShrinker(context)
    private val testFolder = File(context.cacheDir, "pdf-shrinker-test")
    private val workFolder = File(testFolder, "work")
    private val source = File(testFolder, "source.pdf")
    private val sourceUri: String get() = Uri.fromFile(source).toString()
    private val output = File(testFolder, "smaller.pdf")
    private val progress = mutableListOf<JobProgress>()

    /** "Medium": 150 DPI, JPEG 60. */
    private val medium = PageEncoding(dotsPerInch = 150, jpegQuality = 60)

    @Before
    fun setUp() {
        workFolder.mkdirs()
        PDFBoxResourceLoader.init(context)
    }

    @After
    fun tearDown() {
        testFolder.deleteRecursively()
    }

    @Test
    fun picturesBecomeSmallerJpegsAndTextStaysText() {
        writeSource { document ->
            val photo = JPEGFactory.createFromByteArray(document, photoJpeg(2400, 3200))
            document.addPage(page(document, photo, text = "Electricity bill 12345"))
        }

        val report = shrinkPictures()

        assertTrue("${output.length()} < ${source.length()}", output.length() < source.length() / 3)
        smaller { document ->
            val picture = pictures(document.getPage(0)).single()
            // A4 at 150 DPI is 1240 × 1754: the 2400 × 3200 photo now fits inside.
            assertTrue("${picture.width} × ${picture.height}", picture.height <= 1754)
            assertTrue(picture.width <= 1240)
            assertEquals(COSName.DCT_DECODE, picture.cosObject.filters)
            assertTrue(PDFTextStripper().getText(document).contains("Electricity bill 12345"))
        }
        assertEquals(ShrinkReport(source.length(), 1, pictureCount = 1, hasText = true), report)
    }

    @Test
    fun aPngPictureBecomesASmallerJpeg() {
        writeSource { document ->
            val photo = LosslessFactory.createFromImage(document, photoBitmap(1800, 2400))
            document.addPage(page(document, photo))
        }

        shrinkPictures()

        assertTrue(output.length() < source.length() / 3)
        smaller { document ->
            val picture = pictures(document.getPage(0)).single()
            assertEquals(COSName.DCT_DECODE, picture.cosObject.filters)
            assertEquals(1240, picture.width)
        }
    }

    @Test
    fun aGreyPictureStaysGreyAndTheRightWayRound() {
        writeSource { document ->
            // Left half black, right half white, in grey (one colour per pixel), compressed.
            val width = 2000
            val height = 2800
            val samples = ByteArray(width * height) { if (it % width < width / 2) 0 else -1 }
            val packed = ByteArrayOutputStream().use { bytes ->
                DeflaterOutputStream(bytes).use { it.write(samples) }
                bytes.toByteArray()
            }
            val picture = PDImageXObject(
                document,
                ByteArrayInputStream(packed),
                COSName.FLATE_DECODE,
                width,
                height,
                8,
                PDDeviceGray.INSTANCE,
            )
            document.addPage(page(document, picture))
        }

        shrinkPictures()

        smaller { document ->
            val picture = pictures(document.getPage(0)).single()
            val bitmap = picture.image
            val left = bitmap.getPixel(bitmap.width / 4, bitmap.height / 2)
            val right = bitmap.getPixel(bitmap.width * 3 / 4, bitmap.height / 2)
            assertTrue("left ${Color.red(left)}", Color.red(left) < 40)
            assertTrue("right ${Color.red(right)}", Color.red(right) > 215)
        }
    }

    @Test
    fun aPictureOnManyPagesIsMadeSmallerOnceAndStaysShared() {
        writeSource { document ->
            val photo = JPEGFactory.createFromByteArray(document, photoJpeg(2400, 3200))
            repeat(3) { document.addPage(page(document, photo)) }
        }

        val report = shrinkPictures()

        assertEquals(1, report.pictureCount)
        smaller { document ->
            val first = pictures(document.getPage(0)).single().cosObject
            assertSame(first, pictures(document.getPage(2)).single().cosObject)
        }
    }

    @Test
    fun aSeeThroughPictureKeepsWhatIsSeeThrough() {
        writeSource { document ->
            val photo = photoBitmap(1800, 2400).apply {
                // The top half is see-through.
                setHasAlpha(true)
                val clear = IntArray(width * height / 2)
                setPixels(clear, 0, width, 0, 0, width, height / 2)
            }
            document.addPage(page(document, LosslessFactory.createFromImage(document, photo)))
        }
        PDDocument.load(source).use { document ->
            assertNotNull(pictures(document.getPage(0)).single().softMask)
        }

        shrinkPictures()

        smaller { document ->
            val picture = pictures(document.getPage(0)).single()
            assertEquals(COSName.DCT_DECODE, picture.cosObject.filters)
            assertNotNull(picture.softMask)
        }
    }

    @Test
    fun smallPicturesStayAsTheyAre() {
        writeSource { document ->
            val logo = LosslessFactory.createFromImage(document, photoBitmap(60, 40))
            document.addPage(page(document, logo))
        }

        val report = shrinkPictures()

        assertEquals(0, report.pictureCount)
        smaller { document ->
            assertEquals(
                COSName.FLATE_DECODE,
                pictures(document.getPage(0)).single().cosObject.filters,
            )
        }
    }

    @Test
    fun uncompressedDrawingsAreCompressedAndTheTextStays() {
        writeSource { document ->
            val page = PDPage(PDRectangle.A4)
            document.addPage(page)
            PDPageContentStream(document, page, PDPageContentStream.AppendMode.OVERWRITE, false)
                .use { content ->
                    repeat(40) { line ->
                        content.beginText()
                        content.setFont(PDType1Font.HELVETICA, 10f)
                        content.newLineAtOffset(40f, 800f - line * 18)
                        content.showText("Line $line of a statement with no pictures at all")
                        content.endText()
                    }
                }
        }

        val report = shrinkPictures()

        assertEquals(0, report.pictureCount)
        assertTrue(report.hasText)
        smaller { document ->
            val contents = document.getPage(0).contentStreams.next().cosObject
            assertEquals(COSName.FLATE_DECODE, contents.filters)
            assertTrue(PDFTextStripper().getText(document).contains("Line 39 of a statement"))
        }
        assertTrue(output.length() < source.length())
    }

    @Test
    fun redrawingMakesOnePicturePerPageTheSameSizeAsBefore() {
        writeSource { document ->
            val photo = JPEGFactory.createFromByteArray(document, photoJpeg(2400, 3200))
            document.addPage(page(document, photo, text = "Page one"))
            document.addPage(page(document, null, text = "Page two", size = PDRectangle.LETTER))
        }

        val pages = runBlocking {
            output.outputStream().use {
                shrinker.redrawPages(sourceUri, PageEncoding(100, 40), it, workFolder) { p ->
                    progress += p
                }
            }
        }

        assertEquals(2, pages)
        assertEquals(listOf(JobProgress(1, 2), JobProgress(2, 2)), progress)
        smaller { document ->
            assertEquals(2, document.numberOfPages)
            assertEquals(PDRectangle.A4.width.toInt(), document.getPage(0).mediaBox.width.toInt())
            assertEquals(
                PDRectangle.LETTER.width.toInt(),
                document.getPage(1).mediaBox.width.toInt(),
            )
            val picture = pictures(document.getPage(0)).single()
            // A4 at 100 DPI: 827 pixels wide.
            assertEquals(827, picture.width, 1)
            assertEquals(1, pictures(document.getPage(1)).size)
            // The text is part of the pictures now.
            assertFalse(PDFTextStripper().getText(document).contains("Page"))
        }
        assertTrue(output.length() < source.length())
    }

    @Test
    fun theProgressCountsThePages() {
        writeSource { document ->
            repeat(3) { document.addPage(page(document, null, text = "Page $it")) }
        }

        shrinkPictures()

        assertEquals((1..3).map { JobProgress(it, 3) }, progress)
    }

    @Test
    fun thePdfItselfDoesntChange() {
        writeSource { document ->
            val photo = JPEGFactory.createFromByteArray(document, photoJpeg(1200, 1600))
            document.addPage(page(document, photo, text = "Bill"))
        }
        val before = source.readBytes()

        shrinkPictures()
        runBlocking {
            File(testFolder, "drawn.pdf").outputStream().use {
                shrinker.redrawPages(sourceUri, medium, it, workFolder) {}
            }
        }

        assertArrayEquals(before, source.readBytes())
    }

    @Test
    fun aLockedPdfIsAProblemBothWays() {
        writeSource { document ->
            document.addPage(page(document, null, text = "Secret"))
            val policy = StandardProtectionPolicy("owner", "test123", AccessPermission())
            policy.encryptionKeyLength = 256
            document.protect(policy)
        }

        assertThrows(PdfPasswordException::class.java) { shrinkPictures() }
        assertThrows(PdfPasswordException::class.java) {
            runBlocking {
                output.outputStream().use {
                    shrinker.redrawPages(sourceUri, medium, it, workFolder) {}
                }
            }
        }
    }

    @Test
    fun aFileThatIsntAPdfIsAProblemBothWays() {
        source.parentFile?.mkdirs()
        source.writeText("Not a PDF")

        assertThrows(UnreadablePdfException::class.java) { shrinkPictures() }
        assertThrows(UnreadablePdfException::class.java) {
            runBlocking {
                output.outputStream().use {
                    shrinker.redrawPages(sourceUri, medium, it, workFolder) {}
                }
            }
        }
    }

    private fun shrinkPictures(encoding: PageEncoding = medium): ShrinkReport = runBlocking {
        output.outputStream().use {
            shrinker.shrinkPictures(sourceUri, encoding, it, workFolder) { p -> progress += p }
        }
    }

    private fun writeSource(build: (PDDocument) -> Unit) {
        source.parentFile?.mkdirs()
        PDDocument().use { document ->
            build(document)
            document.save(source)
        }
    }

    private fun <T> smaller(read: (PDDocument) -> T): T = PDDocument.load(output).use(read)

    /** A page with [picture] filling it (inside a small margin) and [text] at the top. */
    private fun page(
        document: PDDocument,
        picture: PDImageXObject?,
        text: String? = null,
        size: PDRectangle = PDRectangle.A4,
    ): PDPage {
        val page = PDPage(size)
        PDPageContentStream(document, page).use { content ->
            if (picture != null) {
                content.drawImage(picture, 20f, 20f, size.width - 40, size.height - 80)
            }
            if (text != null) {
                content.beginText()
                content.setFont(PDType1Font.HELVETICA, 14f)
                content.newLineAtOffset(20f, size.height - 40)
                content.showText(text)
                content.endText()
            }
        }
        return page
    }

    private fun pictures(page: PDPage): List<PDImageXObject> =
        page.resources.xObjectNames.map { page.resources.getXObject(it) }
            .filterIsInstance<PDImageXObject>()

    /** The sample photo, [width] × [height]: as big as a scanner's page at 300 DPI. */
    private fun photoBitmap(
        width: Int,
        height: Int,
    ): Bitmap {
        val small = instrumentation.context.assets.open("photo_portrait.jpg").use {
            checkNotNull(BitmapFactory.decodeStream(it))
        }
        val scaled = small.scale(width, height)
        // A copy that can be changed (some tests make part of it see-through).
        return scaled.copy(Bitmap.Config.ARGB_8888, true).also {
            scaled.recycle()
            if (scaled !== small) small.recycle()
        }
    }

    private fun photoJpeg(
        width: Int,
        height: Int,
    ): ByteArray {
        val bitmap = photoBitmap(width, height)
        return ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)
            bitmap.recycle()
            it.toByteArray()
        }
    }

    private fun assertEquals(
        expected: Int,
        actual: Int,
        within: Int,
    ) = assertTrue("expected $expected, was $actual", kotlin.math.abs(expected - actual) <= within)
}
