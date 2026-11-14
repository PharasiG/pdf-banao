package io.github.zav.pdfbanao.core.model

import java.time.Instant

/**
 * One PDF in "My PDFs" (PRD F9): a PDF the app made, or one the user opened in the app.
 *
 * @property id the PDF's number in the app's list.
 * @property uri the file's address (a `content://` URI, as text). Other apps can open it when the
 *   app shares it.
 * @property name the file's name, with ".pdf", like "PDF_Banao_16-Oct-2026_14-30.pdf".
 * @property createdAt when the app made or first opened it.
 * @property isLocked true if the PDF needs a password to open. Its [pageCount] is 0 if the app
 *   hasn't been able to count its pages.
 * @property isImported true for a PDF the user opened in the app from somewhere else (task 3.4),
 *   false for one the app made. The app doesn't own an opened PDF's file: deleting it only takes it
 *   off the list, and its name isn't changed.
 */
data class PdfDocumentInfo(
    val id: Long,
    val uri: String,
    val name: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val createdAt: Instant,
    val isLocked: Boolean,
    val isImported: Boolean = false,
)
