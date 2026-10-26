package io.github.zav.pdfbanao.core.image

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.annotation.WorkerThread
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

/**
 * Turns the photos the user picked into pictures ready for a PDF page (docs/ARCHITECTURE.md §3, §6).
 *
 * A photo is read only as big as needed (never a full 12 MP photo for a smaller page) and turned
 * the right way up using its EXIF orientation. Both functions are slow, so call them off the main
 * thread, one photo at a time. Choices are explained in docs/decisions/005-image-processing.md.
 */
class ImageProcessor @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val contentResolver: ContentResolver = context.contentResolver

    /**
     * Reads the photo at [photoUri] (a `content://` or `file://` address) as a bitmap that fits
     * inside [limit], turned the right way up. Transparent parts become white, like paper, and the
     * colours are converted to standard sRGB, which is what PDF viewers expect.
     *
     * The caller owns the bitmap and must `recycle()` it as soon as the page is written.
     *
     * @throws FileNotFoundException if the photo is gone or can no longer be opened.
     * @throws UnreadablePhotoException if the file is not a photo this phone can read.
     */
    @WorkerThread
    fun decode(
        photoUri: String,
        limit: SizeLimit,
    ): Bitmap {
        val uri = photoUri.toUri()
        val storedSize = readSize(uri)
        val orientation = readOrientation(uri)
        // A limit is the same either way round, so the maths can use the photo as it is stored.
        val targetSize = storedSize.fitInside(limit)
        val sampled = decodeSampled(uri, storedSize.sampleSizeFor(targetSize))

        val isReady = PixelSize(sampled.width, sampled.height) == targetSize &&
            orientation == ExifOrientation.NORMAL &&
            !sampled.hasAlpha()
        if (isReady) return sampled
        try {
            return drawUpright(sampled, targetSize, orientation)
        } finally {
            sampled.recycle()
        }
    }

    /**
     * Writes [bitmap] to [output] as a JPEG. [quality] goes from 0 (smallest file) to 100 (best
     * picture). The JPEG has no EXIF data: the pixels are already the right way up, and the photo's
     * location and camera details are left out.
     */
    @WorkerThread
    fun encodeJpeg(
        bitmap: Bitmap,
        quality: Int,
        output: OutputStream,
    ) {
        require(quality in 0..MAX_JPEG_QUALITY) { "quality must be 0 to 100, was $quality" }
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
            throw IOException("Could not write the JPEG")
        }
    }

    /** Reads only the photo's width and height, not its pixels. */
    private fun readSize(uri: Uri): PixelSize {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri).use { BitmapFactory.decodeStream(it, null, options) }
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            throw UnreadablePhotoException("Not a photo this phone can read")
        }
        return PixelSize(options.outWidth, options.outHeight)
    }

    private fun readOrientation(uri: Uri): ExifOrientation {
        val tag = open(uri).use {
            ExifInterface(it).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }
        return ExifOrientation.fromTag(tag)
    }

    private fun decodeSampled(
        uri: Uri,
        sampleSize: Int,
    ): Bitmap {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            // Some phones save photos with more colours than sRGB (like Display P3).
            inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        }
        return open(uri).use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw UnreadablePhotoException("Could not read the photo")
    }

    private fun open(uri: Uri): InputStream = contentResolver.openInputStream(uri)
        ?: throw FileNotFoundException("Could not open the photo")

    /**
     * Draws [source] scaled to exactly [size] (still as stored), then mirrored and turned as
     * [orientation] says, on a white background. Everything happens in one step, so only one
     * extra bitmap is made.
     */
    private fun drawUpright(
        source: Bitmap,
        size: PixelSize,
        orientation: ExifOrientation,
    ): Bitmap {
        val matrix = Matrix().apply {
            setScale(size.width.toFloat() / source.width, size.height.toFloat() / source.height)
            if (orientation.mirrored) postScale(-1f, 1f)
            postRotate(orientation.clockwiseDegrees.toFloat())
            // Mirroring and turning move the picture off the top-left corner. Move it back.
            val bounds = RectF(0f, 0f, source.width.toFloat(), source.height.toFloat())
            mapRect(bounds)
            postTranslate(-bounds.left, -bounds.top)
        }
        val uprightSize = if (orientation.swapsSides) size.swapped() else size
        val upright = createBitmap(uprightSize.width, uprightSize.height, Bitmap.Config.ARGB_8888)
        // A JPEG can't be see-through. Without this, the transparent parts of a PNG turn black.
        upright.eraseColor(Color.WHITE)
        Canvas(upright).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        upright.setHasAlpha(false)
        return upright
    }

    private companion object {
        const val MAX_JPEG_QUALITY = 100
    }
}
