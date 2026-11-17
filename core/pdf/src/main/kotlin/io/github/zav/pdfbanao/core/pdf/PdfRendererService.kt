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
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Draws PDF pages as pictures (docs/ARCHITECTURE.md §3): the small first-page pictures in My PDFs,
 * and the viewer's pages (PRD F10). The Android version is [AndroidPdfRendererService].
 */
interface PdfRendererService {
    /** How many pages the PDF at [uri] has. */
    suspend fun pageCount(uri: String): Int

    /**
     * Draws page [index] (from 0) of the PDF at [uri], [widthPx] pixels wide and as tall as the
     * page's shape needs, on white like paper. Runs off the main thread by itself.
     *
     * @throws FileNotFoundException if the PDF is gone or can no longer be opened.
     * @throws SecurityException if the app may no longer open it, or it is locked with a password.
     * @throws IOException if it is not a PDF this phone can read.
     */
    suspend fun renderPage(
        uri: String,
        index: Int,
        widthPx: Int,
    ): Bitmap

    /**
     * Opens the PDF at [uri] to show many of its pages (the viewer, PRD F10). A PDF locked with a
     * password opens with its [password]. Call [OpenedPdf.close] when done.
     *
     * @throws PdfPasswordException if the PDF needs a password: none was given, or it was wrong.
     * @throws UnreadablePdfException if it is not a PDF this phone can read, or it is damaged.
     * @throws FileNotFoundException if the PDF is gone or can no longer be opened.
     */
    suspend fun open(
        uri: String,
        password: String? = null,
    ): OpenedPdf
}

/** A PDF opened by [PdfRendererService.open]. Its pages are drawn one at a time. */
interface OpenedPdf {
    val pageCount: Int

    /** Each page's height ÷ width, so pages can be laid out before they are drawn. */
    val pageShapes: List<Float>

    /** Draws page [index] (from 0), [widthPx] pixels wide, on white like paper. */
    suspend fun render(
        index: Int,
        widthPx: Int,
    ): Bitmap

    /** Closes the PDF. An unlocked copy made for a password is deleted. */
    suspend fun close()
}

/** The PDF is locked with a password: none was given, or [wasWrong]. */
class PdfPasswordException(
    val wasWrong: Boolean,
) : IOException("The PDF needs its password")

/** The file is not a PDF this phone can read, or it is damaged. */
class UnreadablePdfException(
    cause: Throwable,
) : IOException("Not a PDF this phone can read", cause)

/**
 * [PdfRendererService] with Android's own `PdfRenderer`: nothing to add to the app's size.
 *
 * `PdfRenderer` can't open a PDF locked with a password before Android 15, so a locked PDF is first
 * unlocked with PdfBox into a copy in the app's cache (`cache/work/`), on every Android version
 * the same way. The copy is deleted when the PDF is closed, and on the next app start if the app
 * was closed first (decision 019).
 */
internal class AndroidPdfRendererService @Inject constructor(
    @ApplicationContext private val context: Context,
) : PdfRendererService {
    private val contentResolver: ContentResolver = context.contentResolver

    override suspend fun pageCount(uri: String): Int = withContext(Dispatchers.IO) {
        openFile(uri).use { file -> openPdfRenderer(file, context).use { it.pageCount } }
    }

    override suspend fun renderPage(
        uri: String,
        index: Int,
        widthPx: Int,
    ): Bitmap = withContext(Dispatchers.IO) {
        require(widthPx > 0) { "widthPx must be more than 0, was $widthPx" }
        openFile(uri).use { file ->
            openPdfRenderer(file, context).use { renderer ->
                renderer.openPage(index).use { it.draw(widthPx) }
            }
        }
    }

    override suspend fun open(
        uri: String,
        password: String?,
    ): OpenedPdf = withContext(Dispatchers.IO) {
        if (password ==
            null
        ) {
            return@withContext openRenderer(openFile(uri), unlockedCopyFolder = null)
        }
        val folder = File(File(context.cacheDir, WORK_FOLDER), "view-${UUID.randomUUID()}")
        var isOpen = false
        try {
            if (!folder.mkdirs()) throw IOException("Could not make the folder")
            val copy = unlockedCopy(uri, password, folder)
            val file = ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY)
            openRenderer(file, folder).also { isOpen = true }
        } finally {
            // Wrong password, or anything else: no unlocked copy is left behind.
            if (!isOpen) folder.deleteRecursively()
        }
    }

    private fun openRenderer(
        file: ParcelFileDescriptor,
        unlockedCopyFolder: File?,
    ): OpenedPdf = try {
        AndroidOpenedPdf(openPdfRenderer(file, context), file, unlockedCopyFolder)
    } catch (_: SecurityException) {
        file.close()
        throw PdfPasswordException(wasWrong = false)
    } catch (error: IOException) {
        file.close()
        throw UnreadablePdfException(error)
    }

    /** Unlocks the PDF at [uri] with [password] into a copy in [folder]. */
    private fun unlockedCopy(
        uri: String,
        password: String,
        folder: File,
    ): File {
        PDFBoxResourceLoader.init(context)
        val copy = File(folder, "unlocked.pdf")
        val input = openInput(uri)
        try {
            input.use {
                // Unfinished pages go to a file in the folder, not memory (decision 006).
                val memory = MemoryUsageSetting.setupTempFileOnly().setTempDir(folder)
                PDDocument.load(it, password, memory).use { document ->
                    document.isAllSecurityToBeRemoved = true
                    document.save(copy)
                }
            }
        } catch (_: InvalidPasswordException) {
            throw PdfPasswordException(wasWrong = true)
        } catch (error: IOException) {
            throw UnreadablePdfException(error)
        }
        return copy
    }

    private fun openInput(uri: String): InputStream = contentResolver.openInputStream(uri.toUri())
        ?: throw FileNotFoundException("Could not open the PDF")

    private fun openFile(uri: String): ParcelFileDescriptor =
        contentResolver.openFileDescriptor(uri.toUri(), "r")
            ?: throw FileNotFoundException("Could not open the PDF")

    private companion object {
        /** The app's work folders in the cache; all deleted when the app starts (FileStore). */
        const val WORK_FOLDER = "work"
    }
}

/**
 * An open `PdfRenderer`. It can draw only one page at a time, so drawing and closing take turns.
 */
private class AndroidOpenedPdf(
    private val renderer: PdfRenderer,
    private val file: ParcelFileDescriptor,
    private val unlockedCopyFolder: File?,
) : OpenedPdf {
    private val oneAtATime = Mutex()
    private var isClosed = false

    override val pageCount: Int = renderer.pageCount

    override val pageShapes: List<Float> = List(pageCount) { index ->
        renderer.openPage(index).use { it.height.toFloat() / it.width }
    }

    override suspend fun render(
        index: Int,
        widthPx: Int,
    ): Bitmap {
        require(widthPx > 0) { "widthPx must be more than 0, was $widthPx" }
        return oneAtATime.withLock {
            check(!isClosed) { "The PDF is closed" }
            withContext(Dispatchers.IO) { renderer.openPage(index).use { it.draw(widthPx) } }
        }
    }

    override suspend fun close() {
        oneAtATime.withLock {
            if (isClosed) return
            isClosed = true
            withContext(Dispatchers.IO) {
                renderer.close()
                file.close()
                unlockedCopyFolder?.deleteRecursively()
            }
        }
    }
}

/** Draws this page [widthPx] wide and as tall as its shape needs, on white like paper. */
private fun PdfRenderer.Page.draw(widthPx: Int): Bitmap {
    val heightPx = (widthPx.toLong() * height / width).toInt().coerceAtLeast(1)
    return createBitmap(widthPx, heightPx).apply {
        // PDF pages can be see-through: paper is white.
        eraseColor(Color.WHITE)
        render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
    }
}
