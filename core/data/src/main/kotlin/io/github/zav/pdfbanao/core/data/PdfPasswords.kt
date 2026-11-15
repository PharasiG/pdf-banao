package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PdfLocker
import java.io.File
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject

/**
 * "Lock with password" and "Remove password" (PRD F15): a copy of a PDF locked with a password,
 * or without its password. The PDF itself never changes (PRD §3.6). Passwords are only passed on,
 * never kept or written to a log.
 */
interface PdfPasswords {
    /**
     * Makes a copy of [document] that opens only with [password] (AES-256), named after it, like
     * "Bills_locked.pdf", and saves it like every new PDF ([NewPdfSaver]). In My PDFs it is
     * marked as locked. Run it with [JobRunner] as a long job.
     *
     * @return the new PDF, as it is in My PDFs.
     * @throws IllegalArgumentException if [password] is empty.
     */
    suspend fun lock(
        document: PdfDocumentInfo,
        password: String,
    ): PdfDocumentInfo

    /**
     * Makes a copy of the locked [document] that opens without a password, named after it, like
     * "Bills_unlocked.pdf", and saves it like every new PDF. Run it with [JobRunner] as a long
     * job: a wrong [password] becomes [io.github.zav.pdfbanao.core.model.AppError.WrongPassword].
     *
     * @return the new PDF, as it is in My PDFs.
     */
    suspend fun unlock(
        document: PdfDocumentInfo,
        password: String,
    ): PdfDocumentInfo
}

/** [PdfPasswords] with [PdfLocker], saved by [NewPdfSaver]. */
internal class WorkFolderPdfPasswords @Inject constructor(
    private val saver: NewPdfSaver,
    private val locker: PdfLocker,
    private val clock: Clock,
) : PdfPasswords {
    override suspend fun lock(
        document: PdfDocumentInfo,
        password: String,
    ): PdfDocumentInfo {
        require(password.isNotEmpty()) { "A password is needed" }
        val name = newName(document, remove = UNLOCKED_ENDING, add = LOCKED_ENDING)
        return saver.makeAndSave(name) { folder ->
            val file = File(folder, LOCKED_FILE_NAME)
            val pages = file.outputStream().buffered().use {
                locker.lock(document.uri, password, it, folder)
            }
            MadePdf(file, pages, isLocked = true)
        }
    }

    override suspend fun unlock(
        document: PdfDocumentInfo,
        password: String,
    ): PdfDocumentInfo {
        val name = newName(document, remove = LOCKED_ENDING, add = UNLOCKED_ENDING)
        return saver.makeAndSave(name) { folder ->
            val file = File(folder, UNLOCKED_FILE_NAME)
            val pages = file.outputStream().buffered().use {
                locker.unlock(document.uri, password, it, folder)
            }
            MadePdf(file, pages)
        }
    }

    /**
     * "Bills_locked" after the PDF; a PDF this app unlocked ("Bills_unlocked") becomes
     * "Bills_locked" again rather than "Bills_unlocked_locked", and the other way round. A dated
     * name if its name has nothing usable.
     */
    private fun newName(
        document: PdfDocumentInfo,
        remove: String,
        add: String,
    ): String {
        val base = PdfNames.clean(
            document.name.withoutPdfEnding().removeSuffixIgnoringCase(remove),
        )
        return if (base.isEmpty()) {
            PdfNames.defaultName(LocalDateTime.now(clock))
        } else {
            PdfNames.clean(base + add)
        }
    }

    private fun String.removeSuffixIgnoringCase(suffix: String): String =
        if (length > suffix.length && endsWith(suffix, ignoreCase = true)) {
            dropLast(suffix.length)
        } else {
            this
        }

    private companion object {
        const val LOCKED_FILE_NAME = "locked.pdf"
        const val UNLOCKED_FILE_NAME = "unlocked.pdf"

        /** Not translated: they are part of a file name, like "_joined" (decision 022). */
        const val LOCKED_ENDING = "_locked"
        const val UNLOCKED_ENDING = "_unlocked"
    }
}
