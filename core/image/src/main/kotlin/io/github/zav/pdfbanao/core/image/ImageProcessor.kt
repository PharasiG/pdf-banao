package io.github.zav.pdfbanao.core.image

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.net.Uri
import androidx.annotation.WorkerThread
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

/**
 * Turns the photos the user picked into pictures ready for a PDF page (docs/ARCHITECTURE.md §3, §6).
 *
 * A photo is read only as big as needed (never a full 12 MP photo for a smaller page), turned
 * the right way up using its EXIF orientation, and turned, cut and coloured as the user chose. Both functions are slow, so call them off the main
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
    ): Bitmap = decode(PageSource(photoUri), limit)

    /**
     * Reads [page]'s photo as a bitmap for a PDF page: turned the right way up, then turned, cut and
     * coloured as the user chose (PRD F3), and made just small enough to fit inside [limit].
     * Only as many of the photo's pixels are read as the kept part needs.
     * Otherwise the same as the other [decode].
     */
    @WorkerThread
    fun decode(
        page: PageSource,
        limit: SizeLimit,
    ): Bitmap {
        val uri = page.photoUri.toUri()
        val plan = PagePlan.of(readSize(uri), readOrientation(uri), page, limit)
        val sampled = decodeSampled(uri, plan.sampleSize)

        val isReady = plan.keepsPhotoAsIs &&
            PixelSize(sampled.width, sampled.height) == plan.outputSize &&
            page.filter == PageFilter.Original &&
            !sampled.hasAlpha()
        if (isReady) return sampled
        try {
            return drawPage(sampled, plan, page.filter)
        } finally {
            sampled.recycle()
        }
    }

    /**
     * The width ÷ height of [page]'s photo once it is turned the right way up and turned and cut as
     * the user chose. Only the photo's size and EXIF are read, not its pixels.
     *
     * @throws FileNotFoundException if the photo is gone or can no longer be opened.
     * @throws UnreadablePhotoException if the file is not a photo this phone can read.
     */
    @WorkerThread
    fun aspectRatio(page: PageSource): Float {
        val uri = page.photoUri.toUri()
        val plan = PagePlan.of(readSize(uri), readOrientation(uri), page, limit = null)
        return plan.outputSize.width.toFloat() / plan.outputSize.height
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

    private companion object {
        const val MAX_JPEG_QUALITY = 100
    }
}
