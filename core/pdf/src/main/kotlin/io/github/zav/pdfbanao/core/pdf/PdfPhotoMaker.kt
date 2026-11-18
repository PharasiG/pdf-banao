package io.github.zav.pdfbanao.core.pdf

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PhotoQuality
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** "PDF to photos" (PRD F16): draws a PDF's pages as JPEG photos. */
interface PdfPhotoMaker {
    /**
     * Draws [pages] (from 0, in this order) of the PDF at [uri] as JPEG photos at [quality], one
     * page at a time, so only one page is ever in memory. Each photo is written to a file in
     * [workFolder] and handed to [onPhoto] with its page; the file is deleted when [onPhoto] is
     * done with it. Reports each page. Stops before the next page when cancelled.
     *
     * @throws IllegalArgumentException if [pages] is empty or has a page the PDF doesn't have.
     * @throws PdfPasswordException if the PDF is locked with a password.
     * @throws UnreadablePdfException if it is not a PDF this phone can read, or it is damaged.
     * @throws FileNotFoundException if the PDF is gone or can no longer be opened.
     */
    suspend fun makePhotos(
        uri: String,
        pages: List<Int>,
        quality: PhotoQuality,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
        onPhoto: suspend (pageIndex: Int, photo: File) -> Unit,
    )
}

/**
 * [PdfPhotoMaker] with Android's own `PdfRenderer`, which draws pages the way the app's viewer
 * shows them (decision 027).
 */
internal class RendererPdfPhotoMaker @Inject constructor(
    @ApplicationContext private val context: Context,
) : PdfPhotoMaker {
    private val contentResolver: ContentResolver = context.contentResolver

    override suspend fun makePhotos(
        uri: String,
        pages: List<Int>,
        quality: PhotoQuality,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
        onPhoto: suspend (pageIndex: Int, photo: File) -> Unit,
    ) = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "No pages to make photos of" }
        openRenderer(uri).use { renderer ->
            val pageCount = renderer.pageCount
            require(pages.all { it in 0 until pageCount }) {
                "The PDF has $pageCount pages; asked for $pages"
            }
            pages.forEachIndexed { done, pageIndex ->
                ensureActive()
                onProgress(JobProgress(done + 1, pages.size))
                val photo = File(workFolder, "page-${pageIndex + 1}.jpg")
                try {
                    renderer.openPage(pageIndex).use { drawPhoto(it, quality, photo) }
                    ensureActive()
                    onPhoto(pageIndex, photo)
                } finally {
                    photo.delete()
                }
            }
        }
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

    /**
     * Draws [page] on white like paper, at [quality]'s sharpness (very big pages get at most
     * [MAX_PICTURE_PIXELS]), and saves it as a JPEG in [file]. The picture's memory is freed.
     */
    private fun drawPhoto(
        page: PdfRenderer.Page,
        quality: PhotoQuality,
        file: File,
    ) {
        val size = redrawSize(page.width.toFloat(), page.height.toFloat(), quality.dotsPerInch)
        val bitmap = createBitmap(size.width, size.height)
        // The JPEG is made in memory first: written straight to the file, Android hides why it
        // failed (a full phone) and only says it didn't work. The file's own write says why
        // (decision 031).
        val jpeg = try {
            // PDF pages can be see-through: paper is white.
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            ByteArrayOutputStream(JPEG_BUFFER_BYTES).use {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, it)) {
                    throw IOException("Could not make the JPEG")
                }
                it.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
        file.writeBytes(jpeg)
    }

    private companion object {
        /** A Normal photo's JPEG is a few hundred kB, a High one about 2 MB. The buffer grows. */
        const val JPEG_BUFFER_BYTES = 512 * 1024
    }
}
