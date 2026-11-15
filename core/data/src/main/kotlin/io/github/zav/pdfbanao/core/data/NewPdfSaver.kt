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

    /**
     * Like [makeAndSave], for work that makes several PDFs at once ("Take out pages" with "each
     * page its own PDF"): [make] writes one PDF per name in [names], in the same order, and each
     * is saved as "name.pdf" and added to My PDFs. If [make] fails or is cancelled, nothing is
     * saved; once saving has started, the PDFs saved so far stay.
     *
     * @return the saved PDFs, in the order of [names].
     */
    suspend fun makeAndSaveSeveral(
        names: List<String>,
        make: suspend (workFolder: File) -> List<MadePdf>,
    ): List<PdfDocumentInfo>
}

/**
 * A PDF [NewPdfSaver.makeAndSave]'s `make` has written: the [file] and its [pageCount].
 * [isLocked]: it opens only with a password ("Lock with password"), as My PDFs then shows.
 */
data class MadePdf(
    val file: File,
    val pageCount: Int,
    val isLocked: Boolean = false,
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
    ): PdfDocumentInfo = makeAndSaveSeveral(listOf(name)) { listOf(make(it)) }.single()

    override suspend fun makeAndSaveSeveral(
        names: List<String>,
        make: suspend (workFolder: File) -> List<MadePdf>,
    ): List<PdfDocumentInfo> = withContext(Dispatchers.IO) {
        require(names.isNotEmpty() && names.none { it.isEmpty() }) { "Every PDF needs a name" }
        val folder = fileStore.newWorkFolder()
        try {
            val made = make(folder)
            check(made.size == names.size) { "Made ${made.size} PDFs for ${names.size} names" }
            names.zip(made).map { (name, pdf) ->
                val saved = pdfFolder.save(pdf.file, name)
                // The PDF is in the folder now, so it goes into My PDFs even if Cancel comes now.
                withContext(NonCancellable) {
                    documents.addCreated(saved, pageCount = pdf.pageCount, isLocked = pdf.isLocked)
                }
            }
        } finally {
            // Saved, failed or cancelled: the work folder is no longer needed (ARCHITECTURE §6).
            // NonCancellable: after Cancel, this clean-up must still run.
            withContext(NonCancellable) { fileStore.deleteWorkFolder(folder) }
        }
    }
}
