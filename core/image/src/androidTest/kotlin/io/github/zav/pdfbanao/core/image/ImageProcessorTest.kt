package io.github.zav.pdfbanao.core.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImageProcessorTest {
    private val processor =
        ImageProcessor(InstrumentationRegistry.getInstrumentation().targetContext)
    private val photos = TestPhotos()
    private val bitmaps = mutableListOf<Bitmap>()

    @After
    fun tearDown() {
        bitmaps.forEach(Bitmap::recycle)
        photos.deleteAll()
    }

    @Test
    fun photoThatFitsKeepsItsSize() {
        val bitmap = decode(photos.sample(PORTRAIT), MEDIUM)

        assertSize(1125, 1500, bitmap)
    }

    @Test
    fun portraitPhotoIsMadeSmallerToFit() {
        val bitmap = decode(photos.sample(PORTRAIT), SizeLimit(longSide = 800, shortSide = 600))

        assertSize(600, 800, bitmap)
    }

    @Test
    fun landscapePhotoIsMadeSmallerToFit() {
        val bitmap = decode(photos.sample(LANDSCAPE), SizeLimit(longSide = 800, shortSide = 600))

        assertSize(800, 600, bitmap)
    }

    @Test
    fun photoCanBeMadeMuchSmaller() {
        // Read at a quarter of the size first (inSampleSize 4), then made exactly the right size.
        val bitmap = decode(photos.sample(PORTRAIT), SizeLimit(longSide = 300, shortSide = 200))

        assertSize(200, 267, bitmap)
    }

    @Test
    fun sidewaysPhotoIsTurnedTheRightWayUp() {
        val address = photos.sample(SIDEWAYS)

        val upright = decode(address, MEDIUM)

        assertSize(1400, 933, upright)
        // Every pixel must be where turning the stored photo a quarter turn clockwise puts it.
        val stored = photos.decodeAsStored(address).also { bitmaps += it }
        assertSize(933, 1400, stored)
        var difference = 0L
        var count = 0
        for (x in 0 until upright.width step 7) {
            for (y in 0 until upright.height step 7) {
                difference += colorDifference(
                    upright.getPixel(x, y),
                    stored.getPixel(y, stored.height - 1 - x),
                )
                count++
            }
        }
        val averageDifference = difference.toDouble() / count
        assertTrue("Average difference $averageDifference", averageDifference < 2)
    }

    @Test
    fun sidewaysPhotoIsTurnedAndMadeSmaller() {
        val bitmap = decode(photos.sample(SIDEWAYS), SizeLimit(longSide = 700, shortSide = 500))

        assertSize(700, 467, bitmap)
    }

    @Test
    fun phoneCameraPhotoBecomesAMediumPage() {
        // A 12 MP photo (4000 × 3000), stored sideways like a phone held upright saves it.
        val stored = Quarters.stored(shownWidth = 3000, shownHeight = 4000, tag = 6)
        val address = photos.write("camera.jpg", stored, orientationTag = 6)
        stored.recycle()

        val upright = decode(address, MEDIUM)

        assertSize(1654, 2205, upright)
        assertEquals(Quarters.UPRIGHT, Quarters.of(upright))
    }

    @Test
    fun seeThroughPartsBecomeWhite() {
        // A see-through PNG with a red square in the middle.
        val picture = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        Canvas(picture).drawRect(25f, 25f, 75f, 75f, Paint().apply { color = Color.RED })
        val address = photos.write("sticker.png", picture, Bitmap.CompressFormat.PNG)
        picture.recycle()

        val bitmap = decode(address, MEDIUM)

        assertFalse(bitmap.hasAlpha())
        assertEquals(Color.WHITE, bitmap.getPixel(5, 5))
        assertEquals(Color.RED, bitmap.getPixel(50, 50))
    }

    @Test
    fun jpegOpensAndHasNoExifData() {
        val bitmap = decode(photos.sample(SIDEWAYS), MEDIUM)

        val jpeg = encode(bitmap, quality = 75)

        // Every JPEG file starts with the bytes FF D8.
        assertEquals(0xFF.toByte(), jpeg[0])
        assertEquals(0xD8.toByte(), jpeg[1])
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)
        assertEquals(1400 to 933, options.outWidth to options.outHeight)
        // No EXIF block at all (it starts with the letters "Exif"), so no location or camera details.
        val start = String(jpeg, 0, minOf(jpeg.size, 4096), Charsets.ISO_8859_1)
        assertFalse(start.contains("Exif\u0000"))
        // No orientation tag: the pixels themselves are the right way up now. (ExifInterface
        // reports "undefined" when a photo has no tag.)
        val exif = ExifInterface(ByteArrayInputStream(jpeg))
        assertEquals(
            ExifInterface.ORIENTATION_UNDEFINED,
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL),
        )
    }

    @Test
    fun lowerQualityMakesASmallerJpeg() {
        val bitmap = decode(photos.sample(PORTRAIT), MEDIUM)

        val high = encode(bitmap, quality = 85)
        val small = encode(bitmap, quality = 60)

        assertTrue("High ${high.size} bytes, small ${small.size} bytes", small.size < high.size)
    }

    @Test
    fun qualityMustBeFrom0To100() {
        val bitmap = decode(photos.sample(LANDSCAPE), MEDIUM)

        assertThrows(IllegalArgumentException::class.java) { encode(bitmap, quality = -1) }
        assertThrows(IllegalArgumentException::class.java) { encode(bitmap, quality = 101) }
    }

    @Test
    fun fileThatIsNotAPhotoThrows() {
        val address = photos.writeText("notes.jpg", "This is not a photo.")

        assertThrows(UnreadablePhotoException::class.java) { decode(address, MEDIUM) }
    }

    @Test
    fun missingPhotoThrowsFileNotFound() {
        val address = photos.missing("deleted.jpg")

        assertThrows(FileNotFoundException::class.java) { decode(address, MEDIUM) }
    }

    private fun decode(
        address: String,
        limit: SizeLimit,
    ): Bitmap = processor.decode(address, limit).also { bitmaps += it }

    private fun encode(
        bitmap: Bitmap,
        quality: Int,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        processor.encodeJpeg(bitmap, quality, output)
        return output.toByteArray()
    }

    private fun assertSize(
        width: Int,
        height: Int,
        bitmap: Bitmap,
    ) {
        assertEquals("width × height", width to height, bitmap.width to bitmap.height)
    }

    /** How far apart two colours are: the red, green and blue differences added up (0 to 765). */
    private fun colorDifference(
        first: Int,
        second: Int,
    ): Int = abs(Color.red(first) - Color.red(second)) +
        abs(Color.green(first) - Color.green(second)) +
        abs(Color.blue(first) - Color.blue(second))

    private companion object {
        const val PORTRAIT = "photo_portrait.jpg"
        const val LANDSCAPE = "photo_landscape.jpg"
        const val SIDEWAYS = "photo_exif_rotate90.jpg"

        /** A4 at Medium quality, 200 DPI (docs/ARCHITECTURE.md §6). */
        val MEDIUM = SizeLimit(longSide = 2339, shortSide = 1654)
    }
}
