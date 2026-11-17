package io.github.zav.pdfbanao.core.pdf

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageEncoding
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Makes a PDF smaller ("Make PDF smaller", PRD F11), in one of two ways (docs/ARCHITECTURE.md
 * "Making an existing PDF smaller"). The PdfBox version is [PdfBoxShrinker].
 */
interface PdfShrinker {
    /**
     * The normal way: writes a copy of the PDF at [uri] to [output] with its pictures saved again
     * as smaller JPEGs, at [encoding]'s DPI and JPEG quality. Text stays text. The PDF itself
     * doesn't change; it is read into a temporary file in [workFolder], not memory.
     *
     * [onProgress] counts the PDF's pages. To stop, cancel the coroutine: it stops before the next
     * picture and writes nothing more to [output]. Runs off the main thread by itself.
     *
     * @return what it found, to decide what to try next.
     * @throws PdfPasswordException if the PDF is locked with a password.
     * @throws UnreadablePdfException if it is not a PDF this phone can read, or it is damaged.
     * @throws FileNotFoundException if the PDF is gone or can no longer be opened.
     */
    suspend fun shrinkPictures(
        uri: String,
        encoding: PageEncoding,
        output: OutputStream,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    ): ShrinkReport

    /**
     * The strong way: draws each page of the PDF at [uri] as one picture at [encoding]'s DPI, and
     * writes a new PDF of these pictures (JPEGs of [encoding]'s quality) to [output], each page
     * the same size as before. Much smaller for some PDFs, but text becomes part of a picture:
     * it can't be selected or searched any more, and links and bookmarks are gone.
     *
     * Pages are drawn one at a time. Otherwise like [shrinkPictures], with the same exceptions.
     *
     * @return how many pages the new PDF has.
     */
    suspend fun redrawPages(
        uri: String,
        encoding: PageEncoding,
        output: OutputStream,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    ): Int
}

/**
 * What [PdfShrinker.shrinkPictures] found.
 *
 * @property sourceBytes how big the PDF was.
 * @property pageCount how many pages it has (the new PDF has the same).
 * @property pictureCount how many pictures the normal way can make smaller, with these settings
 *   or smaller ones. 0: smaller settings won't help either.
 * @property hasText true if the pages have text: the strong way would turn it into pictures.
 */
data class ShrinkReport(
    val sourceBytes: Long,
    val pageCount: Int,
    val pictureCount: Int,
    val hasText: Boolean,
)

/**
 * [PdfShrinker] with PdfBox for reading and writing PDFs ([PictureShrinker] does the pictures),
 * and Android's `PdfRenderer` for drawing pages.
 */
internal class PdfBoxShrinker @Inject constructor(
    @ApplicationContext private val context: Context,
) : PdfShrinker {
    private val contentResolver: ContentResolver = context.contentResolver

    init {
        // PdfBox reads a few built-in files (like fonts) from the app. Calling this again is fine.
        PDFBoxResourceLoader.init(context)
    }

    override suspend fun shrinkPictures(
        uri: String,
        encoding: PageEncoding,
        output: OutputStream,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    ): ShrinkReport = withContext(Dispatchers.IO) {
        val input = contentResolver.openInputStream(uri.toUri())
            ?: throw FileNotFoundException("Could not open the PDF")
        val counted = CountingInputStream(input)
        counted.use { load(it, workFolder) }.use { document ->
            val pictures = PictureShrinker(encoding)
            val pages = document.pages
            val total = pages.count
            pages.forEachIndexed { index, page ->
                ensureActive()
                onProgress(JobProgress(index + 1, total))
                pictures.shrinkPage(page) { ensureActive() }
            }
            ensureActive()
            document.save(output)
            ShrinkReport(
                sourceBytes = counted.count,
                pageCount = total,
                pictureCount = pictures.pictureCount,
                hasText = pictures.hasText,
            )
        }
    }

    override suspend fun redrawPages(
        uri: String,
        encoding: PageEncoding,
        output: OutputStream,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        openRenderer(uri).use { renderer ->
            PDDocument(memoryIn(workFolder)).use { document ->
                val total = renderer.pageCount
                for (index in 0 until total) {
                    ensureActive()
                    onProgress(JobProgress(index + 1, total))
                    val page = renderer.openPage(index).use { drawPage(it, encoding) }
                    addPage(document, page)
                }
                ensureActive()
                document.save(output)
                total
            }
        }
    }

    /** Reads a PDF from [input] into a temporary file in [workFolder], with the app's errors. */
    private fun load(
        input: InputStream,
        workFolder: File,
    ): PDDocument {
        val document = try {
            PDDocument.load(input, memoryIn(workFolder))
        } catch (_: InvalidPasswordException) {
            throw PdfPasswordException(wasWrong = false)
        } catch (error: IOException) {
            throw UnreadablePdfException(error)
        }
        // A PDF with only "owner" restrictions opens without a password; the new PDF has none.
        document.isAllSecurityToBeRemoved = true
        return document
    }

    private fun openRenderer(uri: String): PdfRenderer {
        val file = openFile(uri)
        return try {
            openPdfRenderer(file, context)
        } catch (_: SecurityException) {
            file.close()
            throw PdfPasswordException(wasWrong = false)
        } catch (error: IOException) {
            file.close()
            throw UnreadablePdfException(error)
        }
    }

    private fun openFile(uri: String): ParcelFileDescriptor =
        contentResolver.openFileDescriptor(uri.toUri(), "r")
            ?: throw FileNotFoundException("Could not open the PDF")

    /** Draws [page] on white like paper and saves it as a JPEG; the picture's memory is freed. */
    private fun drawPage(
        page: PdfRenderer.Page,
        encoding: PageEncoding,
    ): DrawnPage {
        val widthPoints = page.width.toFloat()
        val heightPoints = page.height.toFloat()
        val size = redrawSize(widthPoints, heightPoints, encoding.dotsPerInch)
        val bitmap = createBitmap(size.width, size.height)
        val jpeg = try {
            // PDF pages can be see-through: paper is white.
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            ByteArrayOutputStream().use {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, encoding.jpegQuality, it)) {
                    throw IOException("Could not make the JPEG")
                }
                it.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
        return DrawnPage(jpeg, widthPoints, heightPoints)
    }

    /** A page of the new PDF, the size of the old one, filled by its picture. */
    private fun addPage(
        document: PDDocument,
        page: DrawnPage,
    ) {
        val image = JPEGFactory.createFromByteArray(document, page.jpeg)
        val pdfPage = PDPage(PDRectangle(page.widthPoints, page.heightPoints))
        document.addPage(pdfPage)
        PDPageContentStream(document, pdfPage).use {
            it.drawImage(image, 0f, 0f, page.widthPoints, page.heightPoints)
        }
    }

    private class DrawnPage(
        val jpeg: ByteArray,
        val widthPoints: Float,
        val heightPoints: Float,
    )

    private fun memoryIn(workFolder: File): MemoryUsageSetting =
        MemoryUsageSetting.setupTempFileOnly().setTempDir(workFolder)
}

/** Counts the bytes read through it: how big the PDF is. */
private class CountingInputStream(
    input: InputStream,
) : FilterInputStream(input) {
    var count = 0L
        private set

    override fun read(): Int = super.read().also { if (it >= 0) count++ }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int = super.read(buffer, offset, length).also { if (it > 0) count += it }

    override fun skip(bytes: Long): Long = super.skip(bytes).also { count += it }
}
