package io.github.zav.pdfbanao.core.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import io.github.zav.pdfbanao.core.image.SizeLimit
import io.github.zav.pdfbanao.core.model.PageEncoding
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.util.Collections
import java.util.IdentityHashMap

/**
 * The normal way of "Make PDF smaller" (PRD F11, docs/ARCHITECTURE.md "Making an existing PDF
 * smaller"): the pictures on a PDF's pages are saved again as smaller JPEGs, in their place, so
 * every page that shows a picture still shows it. Text, drawings and links don't change.
 *
 * Each picture is read only as big as its page needs at [encoding]'s DPI, one at a time, and its
 * memory is freed before the next one. It is replaced only if its new JPEG is clearly smaller.
 * Pictures this phone can't read well are left as they are: black-and-white scans, special
 * colours (like printing inks), see-through colour keys, and the JPEG 2000 kind.
 *
 * One is made for each PDF and try; it remembers the pictures it has done.
 */
internal class PictureShrinker(
    private val encoding: PageEncoding,
) {
    /** Pictures and drawings already done: a picture on 10 pages is made smaller once. */
    private val done: MutableSet<COSStream> = Collections.newSetFromMap(IdentityHashMap())

    /**
     * How many pictures this way can make smaller (now, or with smaller settings). 0 means
     * smaller settings can't help either.
     */
    var pictureCount = 0
        private set

    /** True once a page or drawing has text: redrawing the pages would make it pictures. */
    var hasText = false
        private set

    /**
     * Makes the pictures on [page] smaller, and the ones in the drawings it uses.
     * [ensureActive] is called before each picture, so Cancel stops it soon.
     */
    fun shrinkPage(
        page: PDPage,
        ensureActive: () -> Unit,
    ) {
        val box = page.cropBox
        val limit = pictureLimit(box.width, box.height, encoding.dotsPerInch)
        page.contentStreams.forEach { compress(it.cosObject) }
        shrinkIn(page.resources.cosObject, limit, ensureActive)
    }

    private fun shrinkIn(
        resources: COSDictionary,
        limit: SizeLimit,
        ensureActive: () -> Unit,
    ) {
        if ((resources.getCOSDictionary(COSName.FONT)?.size() ?: 0) > 0) hasText = true
        val things = resources.getCOSDictionary(COSName.XOBJECT) ?: return
        things.keySet().toList().forEach { name ->
            ensureActive()
            val stream = things.getDictionaryObject(name) as? COSStream
            if (stream != null && done.add(stream)) {
                when (stream.getCOSName(COSName.SUBTYPE)) {
                    COSName.IMAGE -> shrinkPicture(stream, resources, limit)

                    // A drawing that pages use, like a letterhead: its own pictures and text.
                    COSName.FORM -> {
                        compress(stream)
                        stream.getCOSDictionary(COSName.RESOURCES)?.let {
                            shrinkIn(it, limit, ensureActive)
                        }
                    }
                }
            }
        }
    }

    private fun shrinkPicture(
        stream: COSStream,
        resources: COSDictionary,
        limit: SizeLimit,
    ) {
        val picture = ReadablePicture.of(stream, resources) ?: return
        val bitmap = try {
            picture.read(limit)
        } catch (_: IOException) {
            // Damaged: it stays as it is.
            null
        } ?: return
        pictureCount++
        val jpeg = try {
            jpegOf(bitmap)
        } finally {
            bitmap.recycle()
        }
        if (jpeg.bytes.size <= stream.length * MOST_OF_OLD_SIZE) replace(stream, jpeg)
    }

    private fun jpegOf(bitmap: Bitmap): Jpeg {
        val bytes = ByteArrayOutputStream().use {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, encoding.jpegQuality, it)) {
                throw IOException("Could not make the JPEG")
            }
            it.toByteArray()
        }
        return Jpeg(bytes, bitmap.width, bitmap.height)
    }

    private class Jpeg(
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
    )

    /** The picture's data becomes [jpeg]; every page that shows the picture shows the new one. */
    private fun replace(
        stream: COSStream,
        jpeg: Jpeg,
    ) {
        stream.createRawOutputStream().use { it.write(jpeg.bytes) }
        stream.setItem(COSName.FILTER, COSName.DCT_DECODE)
        stream.removeItem(COSName.DECODE_PARMS)
        stream.removeItem(COSName.DP)
        stream.setInt(COSName.WIDTH, jpeg.width)
        stream.setInt(COSName.HEIGHT, jpeg.height)
        stream.setInt(COSName.BITS_PER_COMPONENT, BITS_PER_COLOUR)
        // Android saves every JPEG in colour; grey pictures stay grey in it.
        stream.setItem(COSName.COLORSPACE, COSName.DEVICERGB)
    }

    private companion object {
        /** A new JPEG must be at most 90% of the old picture, or it isn't worth the change. */
        const val MOST_OF_OLD_SIZE = 0.9

        /** JPEGs have 8 bits for each colour of a pixel. */
        const val BITS_PER_COLOUR = 8
    }
}

/**
 * Drawings (page content) that a PDF maker left uncompressed are compressed. They are only
 * instructions, so nothing changes on the page.
 */
private fun compress(stream: COSStream) {
    if (stream.filters != null) return
    val bytes = stream.createInputStream().use { it.readBytes() }
    if (bytes.size < MIN_BYTES_TO_COMPRESS) return
    stream.createOutputStream(COSName.FLATE_DECODE).use { it.write(bytes) }
}

/** Below this, compressing saves too little to matter. */
private const val MIN_BYTES_TO_COMPRESS = 1_000

/**
 * A picture in a PDF this phone can read well, and how to read it: a JPEG ([isJpeg]), or plain
 * samples with 8 bits for each of [components] colours (1: grey, 3: red, green and blue).
 */
private class ReadablePicture(
    private val stream: COSStream,
    private val filters: List<COSName>,
    private val isJpeg: Boolean,
    private val components: Int,
) {
    /** Reads the picture, made small enough to fit inside [limit]. */
    fun read(limit: SizeLimit): Bitmap? = if (isJpeg) readJpeg(limit) else readSamples(limit)

    /** Reads the JPEG only as big as needed; null if Android can't read it. */
    private fun readJpeg(limit: SizeLimit): Bitmap? {
        val bytes = jpegBytes()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val decoded = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            val scale = scaleToFit(bounds.outWidth, bounds.outHeight, limit)
            val options = BitmapFactory.Options().apply {
                inSampleSize = jpegSampleSize(scale)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } else {
            null
        }
        return decoded?.fitInside(limit)
    }

    private fun jpegBytes(): ByteArray = if (filters.size == 1) {
        stream.createRawInputStream().use { it.readBytes() }
    } else {
        // Compressed again on top of the JPEG: undo that, but not the JPEG.
        PDStream(stream).createInputStream(listOf(COSName.DCT_DECODE.name)).use { it.readBytes() }
    }

    /**
     * Reads the samples one row at a time; every few pixels each way are averaged into one, so
     * only the smaller picture is ever in memory.
     */
    private fun readSamples(limit: SizeLimit): Bitmap {
        val width = stream.getInt(COSName.WIDTH)
        val height = stream.getInt(COSName.HEIGHT)
        val averager = SampleAverager(
            width = width,
            components = components,
            step = averagingStep(scaleToFit(width, height, limit)),
        )
        val outHeight = (height / averager.step).coerceAtLeast(1)
        val bitmap = createBitmap(averager.outWidth, outHeight)
        try {
            DataInputStream(stream.createInputStream().buffered()).use { input ->
                repeat(outHeight) { y -> averager.readRow(input, bitmap, y) }
            }
        } catch (error: IOException) {
            bitmap.recycle()
            throw error
        }
        return bitmap.fitInside(limit)
    }

    companion object {
        /**
         * The picture in [stream] if this phone can read it well and it is big enough to be
         * worth making smaller; otherwise null, and it stays as it is.
         */
        fun of(
            stream: COSStream,
            resources: COSDictionary,
        ): ReadablePicture? {
            val filters = filtersOf(stream) ?: return null
            val components = componentsOf(stream.getDictionaryObject(COSName.COLORSPACE), resources)
            val isJpeg = filters.lastOrNull().let {
                it == COSName.DCT_DECODE || it == COSName.DCT_DECODE_ABBREVIATION
            }
            val isPlain = filters.dropLast(if (isJpeg) 1 else 0).all { it in PLAIN_FILTERS }
            val canRead = isPlain && components != null &&
                (isJpeg || stream.getInt(COSName.BITS_PER_COMPONENT) == BITS_PER_COLOUR)
            return if (canRead && isWorthIt(stream)) {
                ReadablePicture(stream, filters, isJpeg, checkNotNull(components))
            } else {
                null
            }
        }

        /** Big enough, and nothing about it that a JPEG in its place would get wrong. */
        private fun isWorthIt(stream: COSStream): Boolean {
            val softMask = stream.getDictionaryObject(COSName.SMASK) as? COSDictionary
            return stream.length >= MIN_PICTURE_BYTES &&
                stream.getInt(COSName.WIDTH) > 0 &&
                stream.getInt(COSName.HEIGHT) > 0 &&
                // A mask, not a picture: black-and-white shapes painted in one colour.
                !stream.getBoolean(COSName.IMAGE_MASK, false) &&
                // Changes the colours: the JPEG would need it too.
                stream.getDictionaryObject(COSName.DECODE) == null &&
                // Colours to see through: a JPEG's colours are never exactly the same again.
                stream.getDictionaryObject(COSName.MASK) !is COSArray &&
                // A see-through mask mixed with the colours needs the picture's own size.
                softMask?.getDictionaryObject(COSName.MATTE) == null
        }

        /** The picture's filters (how it is compressed), or null if they aren't names. */
        private fun filtersOf(stream: COSStream): List<COSName>? =
            when (val filters = stream.filters) {
                null -> emptyList()

                is COSName -> listOf(filters)

                is COSArray -> (0 until filters.size()).map {
                    filters.getObject(it) as? COSName ?: return null
                }

                else -> null
            }

        /**
         * How many colours each pixel has: 1 (grey) or 3 (red, green, blue). Null for any other
         * kind, like printing inks (CMYK) or a list of colours.
         */
        private fun componentsOf(
            colourSpace: COSBase?,
            resources: COSDictionary,
        ): Int? = when (colourSpace) {
            COSName.DEVICERGB -> RGB

            COSName.DEVICEGRAY -> GREY

            // A name the page's resources explain; looked up once, so it can't go round in circles.
            is COSName ->
                resources.getCOSDictionary(COSName.COLORSPACE)
                    ?.getDictionaryObject(colourSpace)
                    ?.takeIf { it !is COSName }
                    ?.let { componentsOf(it, COSDictionary()) }

            is COSArray -> when (colourSpace.getObject(0)) {
                COSName.CALRGB -> RGB

                COSName.CALGRAY -> GREY

                COSName.ICCBASED ->
                    (colourSpace.getObject(1) as? COSStream)
                        ?.getInt(COSName.N)
                        ?.takeIf { it == GREY || it == RGB }

                else -> null
            }

            else -> null
        }

        /** Below this, a picture is too small to be worth changing (a logo, an icon). */
        const val MIN_PICTURE_BYTES = 10_000

        const val BITS_PER_COLOUR = 8
        const val GREY = 1
        const val RGB = 3

        /** Filters that only pack the data, which PdfBox can undo. */
        val PLAIN_FILTERS = setOf(
            COSName.FLATE_DECODE,
            COSName.FLATE_DECODE_ABBREVIATION,
            COSName.LZW_DECODE,
            COSName.LZW_DECODE_ABBREVIATION,
            COSName.ASCII85_DECODE,
            COSName.ASCII85_DECODE_ABBREVIATION,
            COSName.ASCII_HEX_DECODE,
            COSName.ASCII_HEX_DECODE_ABBREVIATION,
            COSName.RUN_LENGTH_DECODE,
            COSName.RUN_LENGTH_DECODE_ABBREVIATION,
        )
    }
}

/**
 * Reads a picture's plain samples (8 bits for each of [components] colours) row by row, and
 * averages each [step] × [step] block of pixels into one pixel.
 */
private class SampleAverager(
    private val width: Int,
    private val components: Int,
    val step: Int,
) {
    val outWidth = (width / step).coerceAtLeast(1)
    private val row = ByteArray(width * components)
    private val sums = IntArray(outWidth * components)
    private val pixels = IntArray(outWidth)

    /** Reads the next [step] rows of samples from [input] into row [y] of [bitmap]. */
    fun readRow(
        input: DataInputStream,
        bitmap: Bitmap,
        y: Int,
    ) {
        sums.fill(0)
        repeat(step) {
            input.readFully(row)
            addRow()
        }
        for (x in 0 until outWidth) pixels[x] = pixel(x)
        bitmap.setPixels(pixels, 0, outWidth, 0, y, outWidth, 1)
    }

    private fun addRow() {
        // Pixels past the last whole block (at most step − 1 of them) are left out.
        val usedSamples = minOf(width, outWidth * step) * components
        for (sample in 0 until usedSamples) {
            val x = sample / components
            sums[x / step * components + sample % components] += row[sample].toInt() and BYTE_MASK
        }
    }

    private fun pixel(x: Int): Int {
        val count = step * step
        val start = x * components
        return if (components == 1) {
            val grey = sums[start] / count
            Color.rgb(grey, grey, grey)
        } else {
            Color.rgb(sums[start] / count, sums[start + 1] / count, sums[start + 2] / count)
        }
    }

    private companion object {
        const val BYTE_MASK = 0xFF
    }
}

/** This picture made small enough to fit inside [limit]; the bigger one's memory is freed. */
private fun Bitmap.fitInside(limit: SizeLimit): Bitmap {
    val scale = scaleToFit(width, height, limit)
    if (scale >= 1f) return this
    val size = scaled(width, height, scale)
    val smaller = scale(size.width, size.height)
    if (smaller !== this) recycle()
    return smaller
}
