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
        val bigPhotos = SAMPLE_PHOTOS.mapIndexed { index, name -> makeBigPhoto(name, seed = index) }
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

    /**
     * A 12 MP photo (4000 × 3000, or 3000 × 4000) made from a sample photo. A little random noise
     * is added, like a real camera's, so its JPEG is not unusually small.
     */
    private fun makeBigPhoto(
        name: String,
        seed: Int,
    ): String {
        val small = instrumentation().context.assets.open(name).use {
            checkNotNull(BitmapFactory.decodeStream(it))
        }
        val isLandscape = small.width > small.height
        val big = Bitmap.createScaledBitmap(
            small,
            if (isLandscape) BIG_LONG_SIDE else BIG_SHORT_SIDE,
            if (isLandscape) BIG_SHORT_SIDE else BIG_LONG_SIDE,
            true,
        )
        small.recycle()
        addNoise(big, Random(seed.toLong()))
        return photos.write("big_$name", big).also { big.recycle() }
    }

    private fun addNoise(
        bitmap: Bitmap,
        random: Random,
    ) {
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            for (x in row.indices) {
                val noise = random.nextInt()
                val pixel = row[x]
                row[x] = Color.rgb(
                    withNoise(Color.red(pixel), noise, shift = 0),
                    withNoise(Color.green(pixel), noise, shift = 8),
                    withNoise(Color.blue(pixel), noise, shift = 16),
                )
            }
            bitmap.setPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
        }
    }

    /** Each colour gets its own 4 bits of the random number [noise]. */
    private fun withNoise(
        channel: Int,
        noise: Int,
        shift: Int,
    ): Int = (channel + (noise shr shift and NOISE_MASK) - NOISE_HALF).coerceIn(0, 255)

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
        const val BIG_LONG_SIDE = 4000
        const val BIG_SHORT_SIDE = 3000

        /** Noise from -8 to +7 on each colour. */
        const val NOISE_MASK = 15
        const val NOISE_HALF = 8

        val SAMPLE_PHOTOS = listOf(
            "photo_portrait.jpg",
            "photo_landscape.jpg",
            "photo_exif_rotate90.jpg",
            "photo_document.jpg",
        )
    }
}
