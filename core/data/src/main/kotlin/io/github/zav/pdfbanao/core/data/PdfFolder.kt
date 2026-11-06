package io.github.zav.pdfbanao.core.data

import java.io.File

/**
 * The phone's `Documents/PDF Banao` folder, where the app saves the PDFs it makes
 * (PRD F5, docs/ARCHITECTURE.md §5). People can find them there in the Files app.
 */
interface PdfFolder {
    /**
     * Copies the finished PDF [file] into the folder as "[name].pdf". If that name is taken, the
     * copy gets the next free one: "[name] (1).pdf", "[name] (2).pdf" … ([PdfNames.unique]).
     *
     * The PDF shows up in the folder only once it is completely written, so no other app ever sees
     * half a file. If this fails or is cancelled before then, nothing is left in the folder.
     *
     * @param name a [PdfNames.clean]ed name, without ".pdf". Must not be empty.
     */
    suspend fun save(
        file: File,
        name: String,
    ): SavedPdf
}

/** A PDF saved in the [PdfFolder]. */
data class SavedPdf(
    /** Where it is (a `content://` URI, as text). Other apps can open it when the app shares it. */
    val uri: String,
    /** Its file name, with ".pdf". */
    val fileName: String,
    val sizeBytes: Long,
)

/** The folder's name inside `Documents`. Not translated: it is a real folder name. */
internal const val PDF_FOLDER_NAME = "PDF Banao"

/** The type of file Android and other apps see for a PDF. */
const val PDF_MIME_TYPE = "application/pdf"
