package io.github.zav.pdfbanao.core.pdf

import android.content.ContentResolver
import android.content.Context
import androidx.core.net.toUri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Joins PDFs, and photos, into one PDF ("Join PDFs", PRD F12). The PdfBox version is [PdfBoxJoiner]. */
interface PdfJoiner {
    /**
     * Writes one PDF to [output] with the pages of [parts], in order: every page of each PDF, and
     * one page per photo. [onProgress] counts the pages, from 1 to all of [parts]' pages: it is called
     * before each PDF is added, and before each photo's page is made.
     *
     * Unfinished pages are kept in temporary files in [workFolder], not in memory. To stop, cancel
     * the coroutine: it stops before the next part and writes nothing to [output]. Runs off the
     * main thread by itself.
     *
     * @return how many pages the joined PDF has.
     * @throws PdfPasswordException if a PDF is locked with a password.
     * @throws UnreadablePdfException if a file is not a PDF this phone can read, or is damaged.
     * @throws FileNotFoundException if a PDF or photo is gone or can no longer be opened.
     */
    suspend fun join(
        parts: List<JoinPart>,
        output: OutputStream,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    ): Int
}

/** One part of a joined PDF, in the order the user chose. */
sealed interface JoinPart {
    /** How many pages it adds, for the progress. */
    val pageCount: Int

    /** Every page of the PDF at [uri] (a content address). */
    data class Pdf(
        val uri: String,
        override val pageCount: Int,
    ) : JoinPart

    /** One page per photo, made with [options] like "Photos to PDF" does. */
    data class Photos(
        val pages: List<PageSource>,
        val options: PdfOptions,
    ) : JoinPart {
        override val pageCount: Int get() = pages.size
    }
}

/**
 * [PdfJoiner] with PdfBox's `PDFMergerUtility`. Each PDF is read into a temporary file in the
 * work folder (not memory), and photos are first made into a PDF there by [creator].
 */
internal class PdfBoxJoiner @Inject constructor(
    @ApplicationContext context: Context,
    private val creator: PdfCreator,
) : PdfJoiner {
    private val contentResolver: ContentResolver = context.contentResolver

    init {
        // PdfBox reads a few built-in files (like fonts) from the app. Calling this again is fine.
        PDFBoxResourceLoader.init(context)
    }

    override suspend fun join(
        parts: List<JoinPart>,
        output: OutputStream,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        require(parts.isNotEmpty()) { "Nothing to join" }
        val total = parts.sumOf { it.pageCount }.coerceAtLeast(1)
        // A PDF may have more pages than My PDFs knows (changed outside the app): never past the end.
        val report = { page: Int -> onProgress(JobProgress(page.coerceIn(1, total), total)) }
        // PdfBox needs every added PDF open until the joined one is saved.
        val added = mutableListOf<PDDocument>()
        try {
            PDDocument(memoryIn(workFolder)).use { joined ->
                val merger = PDFMergerUtility()
                var pagesDone = 0
                parts.forEachIndexed { index, part ->
                    ensureActive()
                    val document = when (part) {
                        is JoinPart.Pdf -> {
                            report(pagesDone + 1)
                            open(part.uri, workFolder)
                        }

                        is JoinPart.Photos -> {
                            val file = File(workFolder, "photos-$index.pdf")
                            val done = pagesDone
                            makePhotosPdf(part, file, workFolder) { report(done + it.current) }
                            load { PDDocument.load(file, memoryIn(workFolder)) }
                        }
                    }
                    added += document
                    merger.appendDocument(joined, document)
                    pagesDone += document.numberOfPages
                }
                ensureActive()
                joined.save(output)
                joined.numberOfPages
            }
        } finally {
            added.forEach { it.close() }
        }
    }

    private suspend fun makePhotosPdf(
        part: JoinPart.Photos,
        file: File,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    ) {
        file.outputStream().buffered().use {
            creator.createFromImages(
                part.pages,
                part.options,
                it,
                workFolder,
                onProgress = onProgress,
            )
        }
    }

    /** Opens the PDF at [uri], read into a temporary file in [workFolder]. */
    private fun open(
        uri: String,
        workFolder: File,
    ): PDDocument {
        val input = contentResolver.openInputStream(uri.toUri())
            ?: throw FileNotFoundException("Could not open the PDF")
        return input.use { stream -> load { PDDocument.load(stream, memoryIn(workFolder)) } }
    }

    /** Runs PdfBox's [loading], turning its errors into the app's. */
    private fun load(loading: () -> PDDocument): PDDocument {
        val document = try {
            loading()
        } catch (_: InvalidPasswordException) {
            throw PdfPasswordException(wasWrong = false)
        } catch (error: IOException) {
            throw UnreadablePdfException(error)
        }
        // A PDF with only "owner" restrictions opens without a password; the joined PDF has none.
        document.isAllSecurityToBeRemoved = true
        return document
    }

    private fun memoryIn(workFolder: File): MemoryUsageSetting =
        MemoryUsageSetting.setupTempFileOnly().setTempDir(workFolder)
}
