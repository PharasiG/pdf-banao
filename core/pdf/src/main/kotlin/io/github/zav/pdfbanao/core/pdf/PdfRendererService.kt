package io.github.zav.pdfbanao.core.pdf

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Draws PDF pages as pictures (docs/ARCHITECTURE.md §3): the small first-page pictures in My PDFs,
 * and the viewer's pages from task 3.3. The Android version is [AndroidPdfRendererService].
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
     * @throws java.io.IOException if it is not a PDF this phone can read.
     */
    suspend fun renderPage(
        uri: String,
        index: Int,
        widthPx: Int,
    ): Bitmap
}

/** [PdfRendererService] with Android's own `PdfRenderer`: nothing to add to the app's size. */
internal class AndroidPdfRendererService @Inject constructor(
    @ApplicationContext context: Context,
) : PdfRendererService {
    private val contentResolver: ContentResolver = context.contentResolver

    override suspend fun pageCount(uri: String): Int =
        withContext(Dispatchers.IO) { open(uri) { it.pageCount } }

    override suspend fun renderPage(
        uri: String,
        index: Int,
        widthPx: Int,
    ): Bitmap = withContext(Dispatchers.IO) {
        require(widthPx > 0) { "widthPx must be more than 0, was $widthPx" }
        open(uri) { renderer ->
            renderer.openPage(index).use { page ->
                val heightPx = (widthPx.toLong() * page.height / page.width).toInt()
                    .coerceAtLeast(1)
                createBitmap(widthPx, heightPx).apply {
                    // PDF pages can be see-through: paper is white.
                    eraseColor(Color.WHITE)
                    page.render(this, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
    }

    private inline fun <T> open(
        uri: String,
        block: (PdfRenderer) -> T,
    ): T {
        val file = contentResolver.openFileDescriptor(uri.toUri(), "r")
            ?: throw FileNotFoundException("Could not open the PDF")
        return file.use { PdfRenderer(it).use(block) }
    }
}
