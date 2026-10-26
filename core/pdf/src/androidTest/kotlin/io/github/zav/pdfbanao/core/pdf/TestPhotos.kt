package io.github.zav.pdfbanao.core.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/**
 * Makes photo files for the tests, in the test app's cache folder, and gives their addresses
 * (`file://` addresses, which `ContentResolver` opens the same way as the photo picker's).
 *
 * A copy of `core/image/src/androidTest/.../TestPhotos.kt`. Test code can't be shared between
 * modules without an extra module, and two small copies are simpler.
 */
internal class TestPhotos {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val folder = File(instrumentation.targetContext.cacheDir, "test-photos")

    init {
        folder.mkdirs()
    }

    /** Copies a sample photo from `androidTest/assets` (see SOURCES.md there). */
    fun sample(name: String): String {
        val file = File(folder, name)
        instrumentation.context.assets.open(name).use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return addressOf(file)
    }

    /** Saves [bitmap] as a JPEG (or PNG), with the EXIF orientation [orientationTag] if given. */
    fun write(
        name: String,
        bitmap: Bitmap,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG,
        orientationTag: Int? = null,
    ): String {
        val file = File(folder, name)
        file.outputStream().use { bitmap.compress(format, 100, it) }
        if (orientationTag != null) {
            ExifInterface(file).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientationTag.toString())
                saveAttributes()
            }
        }
        return addressOf(file)
    }

    fun writeText(
        name: String,
        text: String,
    ): String {
        val file = File(folder, name)
        file.writeText(text)
        return addressOf(file)
    }

    fun missing(name: String): String = addressOf(File(folder, name))

    /** The photo's pixels exactly as stored, without turning it. */
    fun decodeAsStored(address: String): Bitmap =
        checkNotNull(BitmapFactory.decodeFile(Uri.parse(address).path))

    fun deleteAll() {
        folder.deleteRecursively()
    }

    private fun addressOf(file: File): String = Uri.fromFile(file).toString()
}

/**
 * Pictures with four coloured quarters (red, green / blue, yellow), to see which way up a decoded
 * photo is shown.
 */
internal object Quarters {
    /** The colours from top-left to bottom-right when the picture is the right way up. */
    val UPRIGHT = listOf("red", "green", "blue", "yellow")

    private val colors = mapOf(
        "red" to Color.RED,
        "green" to Color.GREEN,
        "blue" to Color.BLUE,
        "yellow" to Color.YELLOW,
    )

    /**
     * Draws the picture the way a camera would store it, so that it is shown as [UPRIGHT],
     * [shownWidth] × [shownHeight], once the EXIF orientation [tag] is applied.
     */
    fun stored(
        shownWidth: Int,
        shownHeight: Int,
        tag: Int,
    ): Bitmap {
        val sideways = tag >= 5
        val width = if (sideways) shownHeight else shownWidth
        val height = if (sideways) shownWidth else shownHeight
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        for (column in 0..1) {
            for (row in 0..1) {
                val left = column * width / 2f
                val top = row * height / 2f
                // Which quarter of the shown picture this stored quarter ends up in.
                val (x, y) = shownPoint(left + width / 4f, top + height / 4f, width, height, tag)
                val isTop = y < shownHeight / 2f
                val isLeft = x < shownWidth / 2f
                paint.color =
                    colors.getValue(UPRIGHT[(if (isTop) 0 else 2) + (if (isLeft) 0 else 1)])
                canvas.drawRect(left, top, left + width / 2f, top + height / 2f, paint)
            }
        }
        return bitmap
    }

    /** The colour names of [bitmap]'s quarters, from top-left to bottom-right. */
    fun of(bitmap: Bitmap): List<String> = listOf(1 to 1, 3 to 1, 1 to 3, 3 to 3).map { (x, y) ->
        nearestColor(bitmap.getPixel(x * bitmap.width / 4, y * bitmap.height / 4))
    }

    private fun nearestColor(pixel: Int): String = colors.minBy { (_, color) ->
        val red = Color.red(pixel) - Color.red(color)
        val green = Color.green(pixel) - Color.green(color)
        val blue = Color.blue(pixel) - Color.blue(color)
        red * red + green * green + blue * blue
    }.key

    /**
     * Where point ([x], [y]) of a stored [width] × [height] photo is shown, written straight from
     * the EXIF standard's description of each tag: where the stored first row and first column go.
     * (Kept separate from the app's own `ExifOrientation` table in `:core:image`, so the tests
     * check that table.)
     */
    private fun shownPoint(
        x: Float,
        y: Float,
        width: Int,
        height: Int,
        tag: Int,
    ): Pair<Float, Float> = when (tag) {
        1 -> x to y

        // first row at the top, first column on the left
        2 -> width - x to y

        // first row at the top, first column on the right
        3 -> width - x to height - y

        // first row at the bottom, first column on the right
        4 -> x to height - y

        // first row at the bottom, first column on the left
        5 -> y to x

        // first row on the left, first column at the top
        6 -> height - y to x

        // first row on the right, first column at the top
        7 -> height - y to width - x

        // first row on the right, first column at the bottom
        8 -> y to width - x

        // first row on the left, first column at the bottom
        else -> error("No EXIF orientation $tag")
    }
}
