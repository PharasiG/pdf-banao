package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * The last step of making a PDF and of every tool (PRD §5): the new PDF is made in a work folder,
 * then saved in `Documents/PDF Banao` ([PdfFolder]) and added to My PDFs ([DocumentRepository]).
 */
interface NewPdfSaver {
    /**
     * Calls [make] with a new, empty work folder. [make] writes the PDF into a file in it and gives
     * back that file with its page count. The PDF is then saved as "[name].pdf" (a taken name gets
     * " (1)": [PdfNames.unique]) and added to My PDFs.
     *
     * The work folder is deleted at the end, whatever happens. If [make] fails or is cancelled,
     * nothing is saved (ARCHITECTURE §6). Run it with [JobRunner], which turns errors into simple
     * messages.
     *
     * @param name a [PdfNames.clean]ed name, without ".pdf". Must not be empty.
     * @return the saved PDF, as it is in My PDFs.
     */
    suspend fun makeAndSave(
        name: String,
        make: suspend (workFolder: File) -> MadePdf,
    ): PdfDocumentInfo
}

/** A PDF [NewPdfSaver.makeAndSave]'s `make` has written: the [file] and its [pageCount]. */
data class MadePdf(
    val file: File,
    val pageCount: Int,
)

/** [NewPdfSaver] with a work folder from [FileStore]. */
internal class WorkFolderNewPdfSaver @Inject constructor(
    private val fileStore: FileStore,
    private val pdfFolder: PdfFolder,
    private val documents: DocumentRepository,
) : NewPdfSaver {
    override suspend fun makeAndSave(
        name: String,
        make: suspend (workFolder: File) -> MadePdf,
    ): PdfDocumentInfo = withContext(Dispatchers.IO) {
        require(name.isNotEmpty()) { "The name must not be empty" }
        val folder = fileStore.newWorkFolder()
        try {
            val made = make(folder)
            val saved = pdfFolder.save(made.file, name)
            // The PDF is in the folder now, so it goes into My PDFs even if Cancel comes now.
            withContext(NonCancellable) { documents.addCreated(saved, pageCount = made.pageCount) }
        } finally {
            // Saved, failed or cancelled: the work folder is no longer needed (ARCHITECTURE §6).
            // NonCancellable: after Cancel, this clean-up must still run.
            withContext(NonCancellable) { fileStore.deleteWorkFolder(folder) }
        }
    }
}
