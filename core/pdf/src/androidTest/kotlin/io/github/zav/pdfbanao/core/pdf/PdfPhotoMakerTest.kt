package io.github.zav.pdfbanao.core.pdf

import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PhotoQuality
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * "PDF to photos" (PRD F16) on real PDFs. Pages of different sizes show which page is which, and
 * each page has a black block in its top-left quarter, so the photo shows the page the right way.
 */
@RunWith(AndroidJUnit4::class)
class PdfPhotoMakerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val maker = RendererPdfPhotoMaker(context)
    private val testFolder = File(context.cacheDir, "pdf-photo-maker-test")
    private val workFolder = File(testFolder, "work")
    private val source = File(testFolder, "source.pdf")
    private val sourceUri: String get() = Uri.fromFile(source).toString()
    private val progress = mutableListOf<JobProgress>()

    /** Photos handed over, by page, as (width, height); and the files they came in. */
    private val sizes = mutableMapOf<Int, Pair<Int, Int>>()
    private val handedFiles = mutableListOf<File>()

    /** Page 1 is A4, page 2 Letter, page 3 A5, page 4 A0 (a poster). */
    private val pageSizes =
        listOf(PDRectangle.A4, PDRectangle.LETTER, PDRectangle.A5, PDRectangle.A0)

    @Before
    fun setUp() {
        workFolder.mkdirs()
        PDFBoxResourceLoader.init(context)
        writeSource { document ->
            pageSizes.forEach { document.addPage(pageWithBlock(document, it)) }
        }
    }

    @After
    fun tearDown() {
        testFolder.deleteRecursively()
    }

    private fun writeSource(fill: (PDDocument) -> Unit) {
        PDDocument().use { document ->
            fill(document)
            document.save(source)
        }
    }

    /** A page of [size] with a black block in its top-left quarter (PDF pages start bottom-left). */
    private fun pageWithBlock(
        document: PDDocument,
        size: PDRectangle,
    ): PDPage = PDPage(size).also { page ->
        PDPageContentStream(document, page).use {
            it.addRect(0f, size.height / 2, size.width / 2, size.height / 2)
            it.fill()
        }
    }

    private fun makePhotos(
        pages: List<Int>,
        quality: PhotoQuality = PhotoQuality.Normal,
        onPhoto: suspend (Int, File) -> Unit = { _, _ -> },
    ) = runBlocking {
        maker.makePhotos(sourceUri, pages, quality, workFolder, { progress += it }) { page, photo ->
            val bitmap = checkNotNull(BitmapFactory.decodeFile(photo.path)) { "Not a JPEG" }
            sizes[page] = bitmap.width to bitmap.height
            bitmap.recycle()
            handedFiles += photo
            onPhoto(page, photo)
        }
    }

    @Test
    fun eachChosenPageBecomesAJpegInTheOrderGiven() {
        val order = mutableListOf<Int>()

        makePhotos(listOf(2, 0)) { page, photo ->
            order += page
            // A real JPEG: it starts with FF D8.
            assertArrayEquals(
                byteArrayOf(0xFF.toByte(), 0xD8.toByte()),
                photo.readBytes().copyOf(2),
            )
        }

        assertEquals(listOf(2, 0), order)
        assertEquals(listOf(JobProgress(1, 2), JobProgress(2, 2)), progress)
        // Normal: 150 DPI. A4 is 8.27 × 11.69 inches, A5 5.83 × 8.27.
        assertAbout(1240 to 1754, sizes[0])
        assertAbout(874 to 1240, sizes[2])
    }

    @Test
    fun highQualityHasTwiceThePixelsEachWay() {
        makePhotos(listOf(0, 1), PhotoQuality.High)

        assertAbout(2480 to 3508, sizes[0])
        // Letter: 8.5 × 11 inches.
        assertAbout(2550 to 3300, sizes[1])
    }

    @Test
    fun aPosterIsKeptSmallEnoughForACheapPhone() {
        makePhotos(listOf(3), PhotoQuality.High)

        val (width, height) = checkNotNull(sizes[3])
        assertTrue("$width × $height", width.toLong() * height <= MAX_PICTURE_PIXELS)
        // Still the shape of A0, and much bigger than A4.
        assertEquals(PDRectangle.A0.height / PDRectangle.A0.width, height.toFloat() / width, 0.01f)
        assertTrue(width > 2480)
    }

    @Test
    fun thePhotoShowsThePageTheRightWayOnWhitePaper() {
        var colours = Pair(0, 0)

        makePhotos(listOf(0)) { _, photo ->
            val bitmap = checkNotNull(BitmapFactory.decodeFile(photo.path))
            colours = bitmap.getPixel(bitmap.width / 4, bitmap.height / 4) to
                bitmap.getPixel(bitmap.width * 3 / 4, bitmap.height * 3 / 4)
            bitmap.recycle()
        }

        val (topLeft, bottomRight) = colours
        assertTrue(
            "Top left should be black: ${Integer.toHexString(topLeft)}",
            Color.red(topLeft) < 40,
        )
        assertTrue(
            "The rest should be white: ${Integer.toHexString(bottomRight)}",
            Color.red(bottomRight) > 215,
        )
    }

    @Test
    fun aTurnedPageGivesATurnedPhoto() {
        writeSource { document ->
            document.addPage(pageWithBlock(document, PDRectangle.A4).apply { rotation = 90 })
        }

        makePhotos(listOf(0))

        assertAbout(1754 to 1240, sizes[0])
    }

    /**
     * Android's `PdfRenderer` gives a page's size in whole points (A4's 595.28 × 841.89 is
     * 595 × 841), so a photo can be a few pixels smaller than the exact size.
     */
    private fun assertAbout(
        expected: Pair<Int, Int>,
        actual: Pair<Int, Int>?,
    ) {
        checkNotNull(actual)
        val near = { want: Int, got: Int -> got in want - SIZE_SLACK..want }
        assertTrue(
            "Expected about $expected, was $actual",
            near(expected.first, actual.first) && near(expected.second, actual.second),
        )
    }

    @Test
    fun noPhotoIsLeftInTheWorkFolder() {
        makePhotos(listOf(0, 1, 2))

        assertEquals(3, handedFiles.size)
        assertTrue(handedFiles.none { it.exists() })
        assertEquals(emptyList<String>(), workFolder.list().orEmpty().toList())
    }

    @Test
    fun cancelStopsBeforeTheNextPage() {
        val handed = mutableListOf<Int>()

        assertThrows(CancellationException::class.java) {
            runBlocking {
                val work = async {
                    maker.makePhotos(sourceUri, listOf(0, 1, 2), PhotoQuality.Normal, workFolder, {
                    }) { page, _ ->
                        handed += page
                        // Cancel comes while the first photo is being kept.
                        this@async.cancel()
                    }
                }
                work.await()
            }
        }

        assertEquals(listOf(0), handed)
        assertEquals(emptyList<String>(), workFolder.list().orEmpty().toList())
    }

    @Test
    fun theOriginalPdfDoesNotChange() {
        val before = source.readBytes()

        makePhotos(listOf(0, 1))

        assertArrayEquals(before, source.readBytes())
    }

    @Test
    fun aPageThePdfDoesNotHaveIsAProblem() {
        assertThrows(IllegalArgumentException::class.java) { makePhotos(listOf(0, 4)) }
        assertThrows(IllegalArgumentException::class.java) { makePhotos(emptyList()) }
        assertFalse(sizes.isNotEmpty())
    }

    @Test
    fun aLockedPdfIsAProblem() {
        writeSource { document ->
            document.addPage(pageWithBlock(document, PDRectangle.A4))
            val policy = StandardProtectionPolicy("owner", "test123", AccessPermission())
            policy.encryptionKeyLength = 256
            document.protect(policy)
        }

        assertThrows(PdfPasswordException::class.java) { makePhotos(listOf(0)) }
    }

    @Test
    fun aFileThatIsntAPdfIsAProblem() {
        source.writeText("Not a PDF")

        assertThrows(UnreadablePdfException::class.java) { makePhotos(listOf(0)) }
    }
}

/** At most 1 point less each way, at 300 DPI. */
private const val SIZE_SLACK = 5
