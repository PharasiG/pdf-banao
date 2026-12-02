package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PhotoQuality
import io.github.zav.pdfbanao.core.pdf.PdfPhotoMaker
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** "PDF to photos" (PRD F16): a PDF's pages as JPEG photos in the Gallery. */
interface PdfToPhotos {
    /**
     * Makes a JPEG photo of each of [pages] (from 0) of [document] at [quality], and saves them in
     * `Pictures/PDF Banao/<PDF's name>/` ([PhotoFolder]), named after the PDF: "Bills_page_1.jpg"…
     * The PDF itself doesn't change, and it doesn't go into My PDFs (they are photos). If it fails
     * or is cancelled, no photo is left. Run it with [JobRunner] as a long job.
     *
     * @return the saved photos, in the order of [pages].
     * @throws IllegalArgumentException if [pages] is empty.
     */
    suspend fun makePhotos(
        document: PdfDocumentInfo,
        pages: List<Int>,
        quality: PhotoQuality,
        onProgress: (JobProgress) -> Unit,
    ): PagePhotos
}

/**
 * The photos "PDF to photos" saved, and the [folderName] they are in (`Pictures/PDF Banao/…`).
 * Also the one photo "Make photo smaller" saved (task 5b.6), with its [madeSmaller] details.
 */
data class PagePhotos(
    val folderName: String,
    val photos: List<PagePhoto>,
    val madeSmaller: PhotoDetails? = null,
)

/**
 * One saved photo: where it is ([uri], as text) and which page it shows ([pageIndex], from 0, or
 * [NOT_A_PAGE] for a photo that isn't a PDF's page).
 */
data class PagePhoto(
    val uri: String,
    val pageIndex: Int,
) {
    companion object {
        const val NOT_A_PAGE = -1
    }
}

/** How big a photo "Make photo smaller" made is: "48 kB · 413 × 531 pixels". */
data class PhotoDetails(
    val sizeBytes: Long,
    val widthPx: Int,
    val heightPx: Int,
)

/** [PdfToPhotos] with [PdfPhotoMaker], a work folder from [FileStore], saved by [PhotoFolder]. */
internal class WorkFolderPdfToPhotos @Inject constructor(
    private val fileStore: FileStore,
    private val photoFolder: PhotoFolder,
    private val photoMaker: PdfPhotoMaker,
    private val clock: Clock,
) : PdfToPhotos {
    override suspend fun makePhotos(
        document: PdfDocumentInfo,
        pages: List<Int>,
        quality: PhotoQuality,
        onProgress: (JobProgress) -> Unit,
    ): PagePhotos = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "No pages to make photos of" }
        val name = PdfNames.clean(document.name.withoutPdfEnding())
            .ifEmpty { PdfNames.defaultName(LocalDateTime.now(clock)) }
        val workFolder = fileStore.newWorkFolder()
        val madePages = mutableListOf<Int>()
        try {
            val saved = photoFolder.saveAll(name) { keeper ->
                photoMaker.makePhotos(
                    uri = document.uri,
                    pages = pages,
                    quality = quality,
                    workFolder = workFolder,
                    onProgress = onProgress,
                ) { pageIndex, photo ->
                    // Not translated: it is part of the file name, like "_page_3" (decision 023).
                    // Not cleaned again: that could cut off the page number of a very long name,
                    // and a cleaned name with "_page_123.jpg" still fits in a file name.
                    keeper.keep(photo, "${name}_page_${pageIndex + 1}")
                    madePages += pageIndex
                }
            }
            check(saved.uris.size == madePages.size) {
                "Saved ${saved.uris.size} photos of ${madePages.size} pages"
            }
            PagePhotos(
                folderName = saved.folderName,
                photos = saved.uris.zip(madePages) { uri, pageIndex -> PagePhoto(uri, pageIndex) },
            )
        } finally {
            // Saved, failed or cancelled: the work folder is no longer needed (ARCHITECTURE §6).
            // NonCancellable: after Cancel, this clean-up must still run.
            withContext(NonCancellable) { fileStore.deleteWorkFolder(workFolder) }
        }
    }
}
