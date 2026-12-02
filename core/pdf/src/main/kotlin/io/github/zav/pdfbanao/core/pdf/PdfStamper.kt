package io.github.zav.pdfbanao.core.pdf

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.net.toUri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PagePlace
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * A picture to put on a page (decisions 038 and 039): [picture] (a PNG, which may be see-through,
 * or a JPEG) fitted inside [place] on page [pageIndex] (from 0), keeping its shape, in the middle
 * of the place. [opacity] below 1 lets the page show through ("Write on copies").
 */
data class PageStamp(
    val pageIndex: Int,
    val picture: File,
    val place: PagePlace,
    val opacity: Float = 1f,
)

/**
 * Puts pictures on a PDF's pages, like a signature ("Sign a PDF", decision 038) or words across
 * every page ("Write on copies", decision 039). The PdfBox version is [PdfBoxStamper].
 */
interface PdfStamper {
    /**
     * Writes a new PDF to [output]: the PDF at [uri] with [stamps] drawn on top of its pages.
     * Everything else stays as it is (text, links, bookmarks, form fields). The PDF itself doesn't
     * change. It is read into a temporary file in [workFolder], not memory.
     *
     * [onProgress] counts the pages that get a stamp. To stop, cancel the coroutine: it stops before
     * the next page and writes nothing to [output]. Runs off the main thread by itself.
     *
     * @throws IllegalArgumentException if [stamps] is empty or one is for a page the PDF doesn't
     *   have.
     * @throws PdfPasswordException if the PDF is locked with a password.
     * @throws UnreadablePdfException if it is not a PDF this phone can read, or it is damaged.
     * @throws FileNotFoundException if the PDF or a picture is gone.
     */
    suspend fun stamp(
        uri: String,
        stamps: List<PageStamp>,
        output: OutputStream,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    )
}

/**
 * [PdfStamper] with PdfBox. Each picture is put into the PDF once, however many pages show it.
 * The picture is drawn turned with the page, so it shows the right way up on a page that is turned
 * (a page's "Rotate", decision 024).
 */
internal class PdfBoxStamper @Inject constructor(
    @ApplicationContext context: Context,
) : PdfStamper {
    private val contentResolver: ContentResolver = context.contentResolver

    init {
        // PdfBox reads a few built-in files (like fonts) from the app. Calling this again is fine.
        PDFBoxResourceLoader.init(context)
    }

    override suspend fun stamp(
        uri: String,
        stamps: List<PageStamp>,
        output: OutputStream,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    ) = withContext(Dispatchers.IO) {
        require(stamps.isNotEmpty()) { "Nothing to put on the pages" }
        val document = open(uri, workFolder)
        try {
            require(stamps.all { it.pageIndex in 0 until document.numberOfPages }) {
                "A stamp is for a page the PDF doesn't have"
            }
            val pictures = mutableMapOf<File, PDImageXObject>()
            val byPage = stamps.groupBy { it.pageIndex }.toSortedMap()
            byPage.entries.forEachIndexed { done, (pageIndex, pageStamps) ->
                ensureActive()
                onProgress(JobProgress(done + 1, byPage.size))
                val page = document.getPage(pageIndex)
                PDPageContentStream(
                    document,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    // Starts from a clean state, whatever the page's own drawing left behind.
                    true,
                ).use { content ->
                    pageStamps.forEach { stamp ->
                        val picture = pictures.getOrPut(stamp.picture) {
                            loadPicture(document, stamp.picture)
                        }
                        draw(content, page, picture, stamp)
                    }
                }
            }
            ensureActive()
            document.save(output)
        } finally {
            document.close()
        }
    }

    /** Draws [picture] fitted inside the stamp's place, as the page shows on screen. */
    private fun draw(
        content: PDPageContentStream,
        page: PDPage,
        picture: PDImageXObject,
        stamp: PageStamp,
    ) {
        val box = page.cropBox
        val turn = ((page.rotation % FULL_TURN) + FULL_TURN) % FULL_TURN
        val isSideways = turn == QUARTER_TURN || turn == THREE_QUARTER_TURN
        val seenWidth = if (isSideways) box.height else box.width
        val seenHeight = if (isSideways) box.width else box.height
        // The place on the page as seen, in points, then the picture's shape inside it.
        val placeWidth = stamp.place.width * seenWidth
        val placeHeight = stamp.place.height * seenHeight
        val scale = minOf(placeWidth / picture.width, placeHeight / picture.height)
        val width = picture.width * scale
        val height = picture.height * scale
        val left = stamp.place.left * seenWidth + (placeWidth - width) / 2f
        val bottom = seenHeight - stamp.place.top * seenHeight - (placeHeight + height) / 2f

        // Where three corners of the picture go on the page itself (not turned).
        fun onPage(
            x: Float,
            y: Float,
        ): Pair<Float, Float> {
            val (pageX, pageY) = when (turn) {
                QUARTER_TURN -> box.width - y to x
                HALF_TURN -> box.width - x to box.height - y
                THREE_QUARTER_TURN -> y to box.height - x
                else -> x to y
            }
            return box.lowerLeftX + pageX to box.lowerLeftY + pageY
        }
        val (originX, originY) = onPage(left, bottom)
        val (rightX, rightY) = onPage(left + width, bottom)
        val (topX, topY) = onPage(left, bottom + height)
        content.saveGraphicsState()
        if (stamp.opacity < 1f) {
            content.setGraphicsStateParameters(
                PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = stamp.opacity },
            )
        }
        content.drawImage(
            picture,
            Matrix(
                rightX - originX,
                rightY - originY,
                topX - originX,
                topY - originY,
                originX,
                originY,
            ),
        )
        content.restoreGraphicsState()
    }

    /** A PNG keeps its see-through parts (a signature has no white box around it). */
    private fun loadPicture(
        document: PDDocument,
        file: File,
    ): PDImageXObject {
        if (!file.isFile) throw FileNotFoundException("The picture is gone")
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bitmap = BitmapFactory.decodeFile(file.path, options)
            ?: throw IOException("Could not read the picture")
        return try {
            LosslessFactory.createFromImage(document, bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    /** Opens the PDF at [uri], read into a temporary file in [workFolder]. */
    private fun open(
        uri: String,
        workFolder: File,
    ): PDDocument {
        val input = openStream(uri)
        val document = try {
            input.use {
                PDDocument.load(it, MemoryUsageSetting.setupTempFileOnly().setTempDir(workFolder))
            }
        } catch (_: InvalidPasswordException) {
            throw PdfPasswordException(wasWrong = false)
        } catch (error: IOException) {
            throw UnreadablePdfException(error)
        }
        // A PDF with only "owner" restrictions opens without a password; the new PDF has none.
        document.isAllSecurityToBeRemoved = true
        return document
    }

    private fun openStream(uri: String) = contentResolver.openInputStream(uri.toUri())
        ?: throw FileNotFoundException("Could not open the PDF")

    private companion object {
        const val QUARTER_TURN = 90
        const val HALF_TURN = 180
        const val THREE_QUARTER_TURN = 270
        const val FULL_TURN = 360
    }
}
