package io.github.zav.pdfbanao.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import io.github.zav.pdfbanao.core.image.ImageProcessor
import io.github.zav.pdfbanao.core.image.UnreadablePhotoException
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.File
import java.io.FileNotFoundException
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfBoxCreatorTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val creator = PdfBoxCreator(context, ImageProcessor(context))
    private val photos = TestPhotos()
    private val testFolder = File(context.cacheDir, "pdf-creator-test")
    private val workFolder = File(testFolder, "work")
    private val output = File(testFolder, "made.pdf")

    @Before
    fun setUp() {
        workFolder.mkdirs()
    }

    @After
    fun tearDown() {
        photos.deleteAll()
        testFolder.deleteRecursively()
    }

    @Test
    fun makesOnePagePerPhotoInTheSameOrder() {
        val colors = listOf(Color.RED, Color.GREEN, Color.BLUE)
        val pages = colors.mapIndexed { index, color ->
            photos.write("photo$index.jpg", solid(color, width = 300, height = 400))
        }

        create(pages)

        assertEquals(3, renderedPageCount())
        colors.forEachIndexed { index, color ->
            assertNear(color, renderPage(index).centrePixel())
        }
    }

    @Test
    fun pagesAreA4AndTurnWithThePhoto() {
        val pages = listOf(
            photos.write("portrait.jpg", solid(Color.RED, width = 300, height = 400)),
            photos.write("landscape.jpg", solid(Color.RED, width = 400, height = 300)),
        )

        create(pages)

        val (portrait, landscape) = pageSizes()
        val a4 = PageSize.A4
        assertEquals(a4.shortSidePoints, portrait.first, POINTS_DELTA)
        assertEquals(a4.longSidePoints, portrait.second, POINTS_DELTA)
        assertEquals(a4.longSidePoints, landscape.first, POINTS_DELTA)
        assertEquals(a4.shortSidePoints, landscape.second, POINTS_DELTA)
    }

    @Test
    fun photoSitsInsideTheSmallMarginOnWhitePaper() {
        // Tall enough to reach the margin at the top of the page.
        create(listOf(photos.write("photo.jpg", solid(Color.BLUE, width = 300, height = 500))))

        // Rendered at 1 pixel per point. The small margin is 18 points.
        val page = renderPage(0)
        assertNear(Color.WHITE, page.getPixel(page.width / 2, 5))
        assertNear(Color.BLUE, page.getPixel(page.width / 2, 25))
    }

    @Test
    fun sidewaysStoredPhotosAreUprightOnThePage() {
        val tags = listOf(
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_ROTATE_180,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSPOSE,
        )
        val pages = tags.map { tag ->
            photos.write(
                name = "quarters$tag.jpg",
                bitmap = Quarters.stored(shownWidth = 400, shownHeight = 300, tag = tag),
                orientationTag = tag,
            )
        }

        create(pages)

        tags.indices.forEach { index ->
            val page = renderPage(index)
            assertTrue("Page ${index + 1} should be landscape", page.width > page.height)
            assertEquals("Page ${index + 1}", Quarters.UPRIGHT, Quarters.of(page))
        }
    }

    @Test
    fun samplePhotosMakeAPdfAndroidCanOpen() {
        val pages = SAMPLE_PHOTOS.map(photos::sample)

        create(pages)

        assertEquals(SAMPLE_PHOTOS.size, renderedPageCount())
        // photo_exif_rotate90.jpg is stored on its side but shown as landscape (see SOURCES.md).
        val (width, height) = pageSizes()[2]
        assertTrue("The EXIF photo should get a landscape page", width > height)
    }

    @Test
    fun bigPhotoIsStoredAtTheSizeTheQualityNeeds() {
        create(listOf(photos.write("big.jpg", solid(Color.GRAY, width = 4000, height = 3000))))

        // Medium inside the small margin is 2239 × 1554 at most, so 4000 × 3000 becomes 2072 × 1554.
        assertEquals(listOf(2072 to 1554), imageSizes())
    }

    @Test
    fun reportsEachPageJustBeforeMakingIt() {
        val pages = List(3) { photos.write("photo$it.jpg", solid(Color.RED, 30, 40)) }
        val progress = mutableListOf<JobProgress>()

        create(pages) { progress += it }

        assertEquals(listOf(JobProgress(1, 3), JobProgress(2, 3), JobProgress(3, 3)), progress)
    }

    @Test
    fun keepsUnfinishedPagesInATemporaryFileAndDeletesItAtTheEnd() {
        val pages = List(2) { photos.write("photo$it.jpg", solid(Color.RED, 300, 400)) }
        val filesDuringJob = mutableListOf<List<String>>()

        create(pages) { filesDuringJob += workFolder.list().orEmpty().toList() }

        assertTrue(
            "PdfBox should keep pages in a file in the work folder: $filesDuringJob",
            filesDuringJob.last().any { it.startsWith("PDFBox") },
        )
        assertEquals(emptyList<String>(), workFolder.list().orEmpty().toList())
    }

    @Test
    fun cancellingStopsBeforeTheNextPageAndWritesNothing() {
        val pages = List(5) { photos.write("photo$it.jpg", solid(Color.RED, 300, 400)) }
        val progress = mutableListOf<Int>()
        var failure: Throwable? = null

        runBlocking {
            val job = launch(Dispatchers.Default) {
                try {
                    output.outputStream().use { out ->
                        creator.createFromImages(toPages(pages), PdfOptions(), out, workFolder) {
                            progress += it.current
                            if (it.current == 2) cancel()
                        }
                    }
                } catch (e: CancellationException) {
                    failure = e
                    throw e
                }
            }
            job.join()
        }

        assertTrue(failure is CancellationException)
        assertEquals(listOf(1, 2), progress)
        assertEquals(0L, output.length())
        assertEquals(emptyList<String>(), workFolder.list().orEmpty().toList())
    }

    @Test
    fun missingPhotoFailsWithFileNotFound() {
        val pages = listOf(
            photos.write("photo.jpg", solid(Color.RED, 30, 40)),
            photos.missing("gone.jpg"),
        )

        assertThrows(FileNotFoundException::class.java) { create(pages) }
    }

    @Test
    fun fileThatIsNotAPhotoFailsWithUnreadablePhoto() {
        val pages = listOf(photos.writeText("notes.jpg", "This is not a photo."))

        assertThrows(UnreadablePhotoException::class.java) { create(pages) }
    }

    @Test
    fun noPhotosIsAMistake() {
        assertThrows(IllegalArgumentException::class.java) { create(emptyList()) }
    }

    private fun toPages(photoUris: List<String>) = photoUris.map(::PageSource)

    private fun create(
        photoUris: List<String>,
        options: PdfOptions = PdfOptions(),
        onProgress: (JobProgress) -> Unit = {},
    ) = runBlocking {
        output.outputStream().buffered().use {
            creator.createFromImages(
                toPages(photoUris),
                options,
                it,
                workFolder,
                onProgress = onProgress,
            )
        }
    }

    private fun solid(
        color: Int,
        width: Int,
        height: Int,
    ): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        eraseColor(color)
    }

    /** Page sizes in points, read with PdfBox. */
    private fun pageSizes(): List<Pair<Float, Float>> = PDDocument.load(output).use { document ->
        document.pages.map { it.mediaBox.width to it.mediaBox.height }
    }

    /** The pixel size of each page's photo, as stored inside the PDF. */
    private fun imageSizes(): List<Pair<Int, Int>> = PDDocument.load(output).use { document ->
        document.pages.map { page ->
            val name = page.resources.xObjectNames.single()
            val image = page.resources.getXObject(name) as PDImageXObject
            image.width to image.height
        }
    }

    /** Opens the PDF with Android's own PDF reader, as other apps on the phone would. */
    private fun <T> withRenderer(block: (PdfRenderer) -> T): T =
        ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use(block)
        }

    private fun renderedPageCount(): Int = withRenderer { it.pageCount }

    /** Draws page [index] at 1 pixel per point, on white like paper. */
    private fun renderPage(index: Int): Bitmap = withRenderer { renderer ->
        renderer.openPage(index).use { page ->
            Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.WHITE)
                page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }

    private fun Bitmap.centrePixel(): Int = getPixel(width / 2, height / 2)

    /** JPEG changes colours a little, so allow a small difference. */
    private fun assertNear(
        expected: Int,
        actual: Int,
    ) {
        val difference = listOf(
            Color.red(expected) - Color.red(actual),
            Color.green(expected) - Color.green(actual),
            Color.blue(expected) - Color.blue(actual),
        ).maxOf { abs(it) }
        assertTrue(
            "Expected #%06X, got #%06X".format(expected and 0xFFFFFF, actual and 0xFFFFFF),
            difference <= COLOR_TOLERANCE,
        )
    }

    private companion object {
        const val COLOR_TOLERANCE = 24
        const val POINTS_DELTA = 0.01f

        val SAMPLE_PHOTOS = listOf(
            "photo_portrait.jpg",
            "photo_landscape.jpg",
            "photo_exif_rotate90.jpg",
            "photo_document.jpg",
        )
    }
}
