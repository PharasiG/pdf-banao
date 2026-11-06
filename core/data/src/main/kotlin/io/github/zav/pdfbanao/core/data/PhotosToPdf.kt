package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageEncoding
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.pdf.PdfCreator
import java.io.File
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Makes a PDF file from the user's photos ("Photos to PDF", PRD F1). */
interface PhotosToPdf {
    /**
     * Makes one PDF from [pages], one page at a time, saves it in `Documents/PDF Banao` as
     * "[name].pdf" ([PdfFolder]) and adds it to My PDFs ([DocumentRepository]).
     * [onProgress] is called before each page.
     *
     * [name] is cleaned with [PdfNames.clean]. If nothing is left, the PDF gets
     * [PdfNames.defaultName]. If the job fails or is cancelled before the PDF is saved, nothing is
     * left behind. Run it with [JobRunner], which turns errors into simple messages.
     *
     * With a size limit ([PdfOptions.targetSizeBytes]), the PDF is made again at lower settings
     * until it fits ([findBestFit]); [onProgress] then counts the tries too. If even the lowest
     * setting is too big, nothing is saved and the job fails with
     * [io.github.zav.pdfbanao.core.model.AppError.TargetSizeNotReached].
     *
     * @return the saved PDF, as it is in My PDFs. Its name may end in " (1)" if [name] was taken.
     */
    suspend fun makePdf(
        pages: List<PageSource>,
        options: PdfOptions,
        name: String,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo
}

/**
 * [PhotosToPdf] that makes the PDF in a new work folder from [FileStore], then copies it into the
 * [PdfFolder]. The work folder is deleted at the end, whatever happens.
 */
internal class WorkFolderPhotosToPdf @Inject constructor(
    private val fileStore: FileStore,
    private val pdfCreator: PdfCreator,
    private val pdfFolder: PdfFolder,
    private val documents: DocumentRepository,
    private val clock: Clock,
) : PhotosToPdf {
    override suspend fun makePdf(
        pages: List<PageSource>,
        options: PdfOptions,
        name: String,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo = withContext(Dispatchers.IO) {
        val fileName = PdfNames.clean(name).ifEmpty {
            PdfNames.defaultName(LocalDateTime.now(clock))
        }
        val folder = fileStore.newWorkFolder()
        try {
            val target = options.targetSizeBytes
            val pdf = if (target == null) {
                makeOne(pages, options, folder, onProgress)
            } else {
                makeSmallEnough(pages, options, target, folder, onProgress)
            }
            val saved = pdfFolder.save(pdf, fileName)
            // The PDF is in the folder now, so it goes into My PDFs even if Cancel comes now.
            withContext(NonCancellable) { documents.addCreated(saved, pageCount = pages.size) }
        } finally {
            // Saved, failed or cancelled: the work folder is no longer needed (ARCHITECTURE §6).
            // NonCancellable: after Cancel, this clean-up must still run.
            withContext(NonCancellable) { fileStore.deleteWorkFolder(folder) }
        }
    }

    private suspend fun makeOne(
        pages: List<PageSource>,
        options: PdfOptions,
        folder: File,
        onProgress: (JobProgress) -> Unit,
        encoding: PageEncoding = options.quality.encoding,
        name: String = PDF_FILE_NAME,
    ): File {
        val pdf = File(folder, name)
        pdf.outputStream().buffered().use {
            pdfCreator.createFromImages(pages, options, it, folder, encoding, onProgress)
        }
        return pdf
    }

    /**
     * Makes the PDF at the best settings that fit [targetBytes]. Only the best fitting try so far is
     * kept; the others are deleted at once, so the phone's storage holds at most two tries.
     */
    private suspend fun makeSmallEnough(
        pages: List<PageSource>,
        options: PdfOptions,
        targetBytes: Long,
        folder: File,
        onProgress: (JobProgress) -> Unit,
    ): File {
        val steps = encodingSteps(options.quality)
        var attempt = 0
        var best: File? = null
        val result = findBestFit(steps.size, targetBytes) { step ->
            attempt++
            val tryNumber = attempt
            val pdf = makeOne(
                pages = pages,
                options = options,
                folder = folder,
                onProgress = { onProgress(it.copy(attempt = tryNumber)) },
                encoding = steps[step],
                name = "try-$tryNumber.pdf",
            )
            val bytes = pdf.length()
            if (bytes <= targetBytes) {
                // Each fitting try is better than the one before (binary search).
                best?.delete()
                best = pdf
            } else {
                pdf.delete()
            }
            bytes
        }
        return when (result) {
            is SizeSearchResult.Fits -> checkNotNull(best)

            is SizeSearchResult.TooBig ->
                throw TargetSizeNotReachedException(targetBytes, result.smallestBytes)
        }
    }

    private companion object {
        const val PDF_FILE_NAME = "output.pdf"
    }
}
