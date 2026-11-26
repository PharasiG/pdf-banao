package io.github.zav.pdfbanao.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Photos from Android's older file picker are put in the order they were taken (question 11),
 * read from real JPEGs' EXIF.
 */
@RunWith(AndroidJUnit4::class)
class DateTakenPhotoOrderTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val order by lazy { DateTakenPhotoOrder(context) }
    private val photos = mutableListOf<File>()

    @After
    fun deletePhotos() {
        photos.forEach { it.delete() }
    }

    @Test
    fun photosComeOldestFirstByTheirExifTime() = runTest {
        val start = 1_800_000_000_000L
        val second = jpeg(takenAt = start + 60_000)
        val first = jpeg(takenAt = start)
        val third = jpeg(takenAt = start + 120_000)

        val ordered = order.byTimeTaken(listOf(second, first, third))

        assertEquals(listOf(first, second, third), ordered)
    }

    @Test
    fun photosTakenInTheSameSecondGoByTheirMilliseconds() = runTest {
        val start = 1_800_000_000_000L
        val later = jpeg(takenAt = start + 700)
        val earlier = jpeg(takenAt = start + 200)

        assertEquals(listOf(earlier, later), order.byTimeTaken(listOf(later, earlier)))
    }

    @Test
    fun photosWithNoTimeAndMissingPhotosGoLast() = runTest {
        val dated = jpeg(takenAt = 1_800_000_000_000L)
        val undated = jpeg(takenAt = null)
        val missing = Uri.fromFile(File(context.cacheDir, "not-there.jpg")).toString()

        val ordered = order.byTimeTaken(listOf(undated, missing, dated))

        assertEquals(listOf(dated, undated, missing), ordered)
    }

    /** A small real JPEG, marked as taken at [takenAt] if not null. Returns its address. */
    private fun jpeg(takenAt: Long?): String {
        val bitmap = createBitmap(40, 60).apply { eraseColor(Color.BLUE) }
        val file = File.createTempFile("photo", ".jpg", context.cacheDir).apply {
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bitmap.recycle()
        }
        if (takenAt != null) markTakenAt(file, takenAt)
        photos += file
        return Uri.fromFile(file).toString()
    }
}
