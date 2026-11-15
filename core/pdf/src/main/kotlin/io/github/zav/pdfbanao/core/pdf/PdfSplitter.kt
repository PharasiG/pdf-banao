package io.github.zav.pdfbanao.core.pdf

import android.content.ContentResolver
import android.content.Context
import androidx.core.net.toUri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.zav.pdfbanao.core.model.JobProgress
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Takes pages out of a PDF into new PDFs ("Take out pages", PRD F13). The PdfBox version is
 * [PdfBoxSplitter].
 */
interface PdfSplitter {
    /**
     * Makes one new PDF per part of [parts], each with those pages (counted from 0, in the order
     * given) of the PDF at [uri], as files in [workFolder]. The PDF itself doesn't change. It is
     * read once, into a temporary file in [workFolder], not memory. [onProgress] counts the pages
     * of all the parts, from 1, before each page is added.
     *
     * To stop, cancel the coroutine: it stops before the next page. Runs off the main thread by
     * itself.
     *
     * @return the new files, in the order of [parts].
     * @throws IllegalArgumentException if a part is empty or a page isn't in the PDF.
     * @throws PdfPasswordException if the PDF is locked with a password.
     * @throws UnreadablePdfException if it is not a PDF this phone can read, or it is damaged.
     * @throws FileNotFoundException if it is gone or can no longer be opened.
     */
    suspend fun split(
        uri: String,
        parts: List<List<Int>>,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    ): List<File>
}

/**
 * [PdfSplitter] with PdfBox: each new PDF gets the pages as they are (size, turn, fonts, pictures,
 * links).
 */
internal class PdfBoxSplitter @Inject constructor(
    @ApplicationContext context: Context,
) : PdfSplitter {
    private val contentResolver: ContentResolver = context.contentResolver

    init {
        // PdfBox reads a few built-in files (like fonts) from the app. Calling this again is fine.
        PDFBoxResourceLoader.init(context)
    }

    override suspend fun split(
        uri: String,
        parts: List<List<Int>>,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    ): List<File> = withContext(Dispatchers.IO) {
        require(parts.isNotEmpty() && parts.none { it.isEmpty() }) { "Every part needs a page" }
        val total = parts.sumOf { it.size }
        open(uri, workFolder).use { source ->
            val pageCount = source.numberOfPages
            require(parts.flatten().all { it in 0 until pageCount }) { "A page isn't in the PDF" }
            var done = 0
            parts.mapIndexed { index, pages ->
                val file = File(workFolder, "part-${index + 1}.pdf")
                // The new PDF uses the pages' own parts (pictures, fonts) from the source, so the
                // source stays open until it is saved.
                PDDocument(memoryIn(workFolder)).use { part ->
                    pages.forEach { pageIndex ->
                        ensureActive()
                        done++
                        onProgress(JobProgress(done, total))
                        val page = source.getPage(pageIndex)
                        val copy = part.importPage(page)
                        // importPage gives the copy the size and turn the page takes from its
                        // group of pages, but not the fonts and pictures: without them its text
                        // or pictures would be missing.
                        if (!page.cosObject.containsKey(COSName.RESOURCES)) {
                            copy.resources = page.resources
                        }
                    }
                    ensureActive()
                    part.save(file)
                }
                file
            }
        }
    }

    /** Opens the PDF at [uri], read into a temporary file in [workFolder]. */
    private fun open(
        uri: String,
        workFolder: File,
    ): PDDocument {
        val input = contentResolver.openInputStream(uri.toUri())
            ?: throw FileNotFoundException("Could not open the PDF")
        val document = input.use { load(it, workFolder) }
        // A PDF with only "owner" restrictions opens without a password; the new ones have none.
        document.isAllSecurityToBeRemoved = true
        return document
    }

    /** Reads the PDF from [input], turning PdfBox's errors into the app's. */
    private fun load(
        input: InputStream,
        workFolder: File,
    ): PDDocument = try {
        PDDocument.load(input, memoryIn(workFolder))
    } catch (_: InvalidPasswordException) {
        throw PdfPasswordException(wasWrong = false)
    } catch (error: IOException) {
        throw UnreadablePdfException(error)
    }

    private fun memoryIn(workFolder: File): MemoryUsageSetting =
        MemoryUsageSetting.setupTempFileOnly().setTempDir(workFolder)
}
