package io.github.zav.pdfbanao.core.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.image.ImageProcessor
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.File
import java.util.Random
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Task 1.3 measurement: how much memory does making a PDF hold on to?
 *
 * Makes a 30-page PDF from 12 MP photos two ways, and logs the time, the file size, and the most
 * memory held while the pages are made:
 * - PdfBox's default, which keeps every finished page's JPEG in memory until the PDF is saved.
 * - What the app uses: finished pages go to a temporary file in the work folder.
 *
 * Results: docs/decisions/006-making-the-pdf.md. Run `./gradlew :core:pdf:connectedDebugAndroidTest`
 * (or the test APK with `adb shell am instrument`), then `adb logcat -d -s PdfCreatorMemory`.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class PdfCreatorMemoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val photos = TestPhotos()
    private val testFolder = File(context.cacheDir, "pdf-memory-test")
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
    fun temporaryFileHoldsLessMemoryThanPdfBoxDefault() {
        val bigPhotos = SAMPLE_PHOTOS.mapIndexed { index, name ->
            photos.bigCameraPhoto(name, seed = index)
        }
        val pages = List(PAGE_COUNT) { PageSource(bigPhotos[it % bigPhotos.size]) }
        // The first run also warms up the code, so it is not counted.
        create(pages.take(2), keepPagesInMemory = false) {}

        val inMemory = measure("PdfBox default (pages in memory)", pages, keepPagesInMemory = true)
        val tempFile = measure("App (pages in a temp file)", pages, keepPagesInMemory = false)

        assertTrue(tempFile.heldBytes < inMemory.heldBytes)
    }

    /** One run that checks memory before every page, then one timed run without the checks. */
    private fun measure(
        label: String,
        pages: List<PageSource>,
        keepPagesInMemory: Boolean,
    ): Measurement {
        val baseline = usedJavaMemory()
        var heldBytes = 0L
        create(pages, keepPagesInMemory) {
            heldBytes = maxOf(heldBytes, usedJavaMemory() - baseline)
        }
        val millis = measureTimeMillis { create(pages, keepPagesInMemory) {} }

        val result = Measurement(output.length(), millis, heldBytes)
        Log.i(
            TAG,
            "$label: ${pages.size} pages, ${result.bytes / KB} KB " +
                "(${result.bytes / pages.size / KB} KB a page), ${result.millis} ms, " +
                "most memory held: ${result.heldBytes / KB} KB",
        )
        return result
    }

    private fun create(
        pages: List<PageSource>,
        keepPagesInMemory: Boolean,
        onPage: () -> Unit,
    ) {
        val creator = PdfBoxCreator(context, ImageProcessor(context), keepPagesInMemory)
        runBlocking {
            output.outputStream().buffered().use {
                creator.createFromImages(pages, PdfOptions(), it, workFolder) { onPage() }
            }
        }
    }

    /** Java memory in use right now, after cleaning up. Page JPEGs are Java memory. */
    private fun usedJavaMemory(): Long {
        val runtime = Runtime.getRuntime()
        runtime.gc()
        return runtime.totalMemory() - runtime.freeMemory()
    }

    private fun instrumentation() = InstrumentationRegistry.getInstrumentation()

    private data class Measurement(
        val bytes: Long,
        val millis: Long,
        val heldBytes: Long,
    )

    private companion object {
        const val TAG = "PdfCreatorMemory"
        const val PAGE_COUNT = 30
        const val KB = 1024

        val SAMPLE_PHOTOS = listOf(
            "photo_portrait.jpg",
            "photo_landscape.jpg",
            "photo_exif_rotate90.jpg",
            "photo_document.jpg",
        )
    }
}
