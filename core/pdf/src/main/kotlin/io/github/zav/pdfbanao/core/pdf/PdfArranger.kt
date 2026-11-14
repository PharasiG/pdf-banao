package io.github.zav.pdfbanao.core.pdf

import android.content.ContentResolver
import android.content.Context
import androidx.core.net.toUri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageTree
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.zav.pdfbanao.core.model.ArrangedPage
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Makes a new PDF from a PDF's pages in a new order, turned, fewer, or with photos added ("Arrange
 * PDF pages", PRD F14). The PdfBox version is [PdfBoxArranger].
 */
interface PdfArranger {
    /**
     * Writes a new PDF to [output] with [pages], in order: pages of the PDF at [uri], turned as
     * asked, and photos as pages made with [photoOptions] like "Photos to PDF" makes them. The PDF
     * itself doesn't change. It is read into a temporary file in [workFolder], not memory.
     *
     * [onProgress] counts the pages, from 1 to all of [pages]: first the photos' pages, as each is
     * made, then the PDF's pages. To stop, cancel the coroutine: it stops before the next page and
     * writes nothing to [output]. Runs off the main thread by itself.
     *
     * @throws IllegalArgumentException if [pages] is empty, or has a page twice or one that isn't
     *   in the PDF.
     * @throws PdfPasswordException if the PDF is locked with a password.
     * @throws UnreadablePdfException if it is not a PDF this phone can read, or it is damaged.
     * @throws FileNotFoundException if the PDF or a photo is gone or can no longer be opened.
     */
    suspend fun arrange(
        uri: String,
        pages: List<ArrangedPage>,
        photoOptions: PdfOptions,
        output: OutputStream,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    )
}

/**
 * [PdfArranger] with PdfBox. The PDF is read once (into a temporary file) and its own list of pages
 * is put in the new order, so each page keeps everything it has (size, links, form fields), and the
 * PDF keeps its bookmarks. Then it is saved as a new file. Photos are first made into a PDF by
 * [creator], and their pages copied in.
 */
internal class PdfBoxArranger @Inject constructor(
    @ApplicationContext context: Context,
    private val creator: PdfCreator,
) : PdfArranger {
    private val contentResolver: ContentResolver = context.contentResolver

    init {
        // PdfBox reads a few built-in files (like fonts) from the app. Calling this again is fine.
        PDFBoxResourceLoader.init(context)
    }

    override suspend fun arrange(
        uri: String,
        pages: List<ArrangedPage>,
        photoOptions: PdfOptions,
        output: OutputStream,
        workFolder: File,
        onProgress: (JobProgress) -> Unit,
    ) = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "A PDF needs a page" }
        val pdfPages = pages.filterIsInstance<ArrangedPage.FromPdf>().map { it.pageIndex }
        require(pdfPages.toSet().size == pdfPages.size) { "A page can only be in the PDF once" }
        val photos = pages.filterIsInstance<ArrangedPage.FromPhoto>().map { it.photo }
        val total = pages.size
        // PdfBox needs the photos' PDF open until the new PDF is saved: it uses their pictures.
        val opened = mutableListOf<PDDocument>()
        try {
            val source = open(uri, workFolder).also { opened += it }
            val oldPages = source.pages.toList()
            require(pdfPages.all { it in oldPages.indices }) { "A page isn't in the PDF" }
            val photosPdf = if (photos.isEmpty()) {
                null
            } else {
                val file = File(workFolder, PHOTOS_FILE_NAME)
                file.outputStream().buffered().use {
                    creator.createFromImages(photos, photoOptions, it, workFolder) { made ->
                        onProgress(JobProgress(made.current, total))
                    }
                }
                load { PDDocument.load(file, memoryIn(workFolder)) }.also { opened += it }
            }
            // A new, flat list of pages replaces the PDF's own; pages not in it are left out.
            oldPages.forEach { it.keepInheritedAttributes() }
            val newPages = PDPageTree()
            source.documentCatalog.cosObject.setItem(COSName.PAGES, newPages.cosObject)
            // Page labels ("i, ii, 1, 2…") go by the old order, so they'd be wrong now.
            source.documentCatalog.pageLabels = null
            var done = photos.size
            var photoIndex = 0
            pages.forEach { page ->
                ensureActive()
                when (page) {
                    is ArrangedPage.FromPdf -> {
                        done++
                        onProgress(JobProgress(done, total))
                        val pdfPage = oldPages[page.pageIndex]
                        pdfPage.rotation = (pdfPage.rotation + page.turn) % FULL_TURN
                        newPages.add(pdfPage)
                    }

                    // importPage adds the copy at the end of the new list.
                    is ArrangedPage.FromPhoto ->
                        source.importPage(checkNotNull(photosPdf).getPage(photoIndex++))
                }
            }
            ensureActive()
            source.save(output)
        } finally {
            opened.forEach { it.close() }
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
        // A PDF with only "owner" restrictions opens without a password; the new PDF has none.
        document.isAllSecurityToBeRemoved = true
        return document
    }

    private fun memoryIn(workFolder: File): MemoryUsageSetting =
        MemoryUsageSetting.setupTempFileOnly().setTempDir(workFolder)

    private companion object {
        const val PHOTOS_FILE_NAME = "photos.pdf"
        const val FULL_TURN = 360
    }
}

/**
 * The things a page can take from the groups of pages it is in (its pictures and fonts, size and
 * turn), copied onto the page itself, so it keeps them when it moves to the new list of pages.
 */
private fun PDPage.keepInheritedAttributes() {
    val own = cosObject
    listOf(COSName.RESOURCES, COSName.MEDIA_BOX, COSName.CROP_BOX, COSName.ROTATE).forEach { key ->
        if (!own.containsKey(key)) {
            PDPageTree.getInheritableAttribute(own, key)?.let { own.setItem(key, it) }
        }
    }
}
