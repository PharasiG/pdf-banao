package io.github.zav.pdfbanao.core.pdf

import android.content.ContentResolver
import android.content.Context
import androidx.core.net.toUri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.PDEncryption
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Locks a PDF with a password, or removes its password ("Lock with password" and "Remove
 * password", PRD F15). The PdfBox version is [PdfBoxLocker].
 *
 * Passwords are only used, never kept or written to a log.
 */
interface PdfLocker {
    /**
     * Writes a copy of the PDF at [uri] to [output], locked with [password]: it opens only with
     * it. Strong encryption: AES with a 256-bit key (PRD F15). Whoever has the password can do
     * everything with the PDF, like print it or copy its text. The PDF itself doesn't change; it
     * is read into a temporary file in [workFolder], not memory.
     *
     * To stop, cancel the coroutine: it stops before writing. Runs off the main thread by itself.
     *
     * @return how many pages the PDF has.
     * @throws IllegalArgumentException if [password] is empty.
     * @throws PdfPasswordNotUsableException if a PDF password can't have some of its characters.
     * @throws PdfPasswordException if the PDF is already locked with a password.
     * @throws UnreadablePdfException if it is not a PDF this phone can read, or it is damaged.
     * @throws FileNotFoundException if it is gone or can no longer be opened.
     */
    suspend fun lock(
        uri: String,
        password: String,
        output: OutputStream,
        workFolder: File,
    ): Int

    /**
     * Writes a copy of the PDF at [uri], locked with [password], to [output] without any
     * password: it opens without one. The PDF itself doesn't change and keeps its password; it is
     * read into a temporary file in [workFolder], not memory.
     *
     * To stop, cancel the coroutine: it stops before writing. Runs off the main thread by itself.
     *
     * @return how many pages the PDF has.
     * @throws PdfPasswordException with `wasWrong` if [password] isn't the PDF's password.
     * @throws UnreadablePdfException if it is not a PDF this phone can read, or it is damaged.
     * @throws FileNotFoundException if it is gone or can no longer be opened.
     */
    suspend fun unlock(
        uri: String,
        password: String,
        output: OutputStream,
        workFolder: File,
    ): Int
}

/**
 * A PDF password can't have some characters, like control characters, or right-to-left letters
 * (Urdu) mixed with left-to-right ones (the PDF rules, "SASLprep"). Other PDF apps couldn't open
 * the PDF with it.
 */
class PdfPasswordNotUsableException(
    cause: Throwable,
) : IOException("The password has characters a PDF password can't have", cause)

/**
 * [PdfLocker] with PdfBox: the pages stay as they are (text, pictures, links, forms, bookmarks).
 */
internal class PdfBoxLocker @Inject constructor(
    @ApplicationContext context: Context,
) : PdfLocker {
    private val contentResolver: ContentResolver = context.contentResolver

    init {
        // PdfBox reads a few built-in files (like fonts) from the app. Calling this again is fine.
        PDFBoxResourceLoader.init(context)
    }

    override suspend fun lock(
        uri: String,
        password: String,
        output: OutputStream,
        workFolder: File,
    ): Int = withContext(Dispatchers.IO) {
        require(password.isNotEmpty()) { "A password is needed" }
        checkUsable(password)
        val document = openInput(uri).use { input ->
            try {
                PDDocument.load(input, memoryIn(workFolder))
            } catch (_: InvalidPasswordException) {
                throw PdfPasswordException(wasWrong = false)
            } catch (error: IOException) {
                throw UnreadablePdfException(error)
            }
        }
        document.use {
            // A PDF with only "owner" restrictions opens without a password. Its old settings
            // (like what may be printed) are not kept: the new lock starts afresh.
            if (it.isEncrypted) it.setEncryptionDictionary(PDEncryption())
            it.protect(protection(password))
            ensureActive()
            it.save(output)
            it.numberOfPages
        }
    }

    override suspend fun unlock(
        uri: String,
        password: String,
        output: OutputStream,
        workFolder: File,
    ): Int = withContext(Dispatchers.IO) {
        val document = openInput(uri).use { input ->
            try {
                PDDocument.load(input, password, memoryIn(workFolder))
            } catch (_: InvalidPasswordException) {
                throw PdfPasswordException(wasWrong = true)
            } catch (_: IllegalArgumentException) {
                // PdfBox found characters a PDF password can't have: it can't be this PDF's.
                throw PdfPasswordException(wasWrong = true)
            } catch (error: IOException) {
                throw UnreadablePdfException(error)
            }
        }
        document.use {
            it.isAllSecurityToBeRemoved = true
            ensureActive()
            it.save(output)
            it.numberOfPages
        }
    }

    /**
     * PdfBox checks a password's characters only when it saves the PDF. A one-page PDF is saved
     * with it first, so that a problem with the password isn't taken for a problem with the PDF.
     */
    private fun checkUsable(password: String) {
        try {
            PDDocument().use {
                it.addPage(PDPage())
                it.protect(protection(password))
                it.save(ByteArrayOutputStream())
            }
        } catch (error: IllegalArgumentException) {
            throw PdfPasswordNotUsableException(error)
        }
    }

    /**
     * AES with a 256-bit key (PDF 2.0's "revision 6"). The same password opens the PDF and allows
     * everything ("owner"): the person with the password can print it, copy its text, and so on.
     */
    private fun protection(password: String): StandardProtectionPolicy =
        StandardProtectionPolicy(password, password, AccessPermission()).apply {
            encryptionKeyLength = AES_KEY_BITS
            isPreferAES = true
        }

    private fun openInput(uri: String): InputStream = contentResolver.openInputStream(uri.toUri())
        ?: throw FileNotFoundException("Could not open the PDF")

    private fun memoryIn(workFolder: File): MemoryUsageSetting =
        MemoryUsageSetting.setupTempFileOnly().setTempDir(workFolder)

    private companion object {
        const val AES_KEY_BITS = 256
    }
}
