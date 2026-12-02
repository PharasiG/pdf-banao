package io.github.zav.pdfbanao.core.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.provider.OpenableColumns
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a PDF in My PDFs is like on the phone now: its name and size, as the Files app shows them. */
data class PdfFileState(
    val name: String,
    val sizeBytes: Long,
)

/**
 * Looks at the PDF files behind My PDFs (PRD F9), for files deleted or renamed outside the app, and
 * keeps the app's permission to open PDFs the user opened from somewhere else (task 3.4).
 */
interface PdfFiles {
    /** The file at [uri] as it is now, or null if it is gone or the app may no longer open it. */
    suspend fun stateOf(uri: String): PdfFileState?

    /**
     * Asks Android to let the app keep opening the file at [uri], also after the phone restarts
     * (docs/ARCHITECTURE.md §5). Android allows it for files picked in its own "open" screen, and
     * for some other apps' files.
     *
     * @return false if Android doesn't allow it: then the app can open the file only for now.
     */
    fun keep(uri: String): Boolean

    /** Gives back the permission [keep] got, when the PDF leaves My PDFs. Fine if there was none. */
    fun letGo(uri: String)

    /**
     * Copies the file at [uri] into the file [to] (in a work folder), for "Save to My PDFs"
     * (question 14). The file at [uri] is only read, never changed.
     *
     * @throws FileNotFoundException if it is gone or the app may no longer open it.
     */
    suspend fun copy(
        uri: String,
        to: File,
    )
}

/**
 * [PdfFiles] through Android's content addresses. Opening the file first finds deleted files on
 * every Android version (Android 8 and 9's own files still answer questions about a deleted file).
 */
internal class ContentResolverPdfFiles @Inject constructor(
    @ApplicationContext context: Context,
) : PdfFiles {
    private val contentResolver: ContentResolver = context.contentResolver

    // On a background thread: asking another app about its file can take a moment (and "Make photo
    // smaller" asks from the screen, task 5b.6).
    override suspend fun stateOf(uri: String): PdfFileState? = withContext(Dispatchers.IO) {
        val address = uri.toUri()
        val isThere = try {
            contentResolver.openFileDescriptor(address, "r")?.use { true } ?: false
        } catch (_: FileNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            // Not an address any app knows any more.
            false
        }
        if (!isThere) return@withContext null
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        contentResolver.query(address, columns, null, null, null)?.use { row ->
            if (!row.moveToFirst()) return@use null
            val name = row.getString(0)
            val size = row.getLong(1)
            if (name.isNullOrBlank()) null else PdfFileState(name, size)
        }
    }

    override fun keep(uri: String): Boolean = try {
        contentResolver.takePersistableUriPermission(uri.toUri(), READ)
        true
    } catch (_: SecurityException) {
        // The app that gave the file didn't allow keeping it.
        false
    }

    override fun letGo(uri: String) {
        try {
            contentResolver.releasePersistableUriPermission(uri.toUri(), READ)
        } catch (_: SecurityException) {
            // There was nothing to give back.
        }
    }

    override suspend fun copy(
        uri: String,
        to: File,
    ) = withContext(Dispatchers.IO) {
        val input = contentResolver.openInputStream(uri.toUri())
            ?: throw FileNotFoundException("Could not open the PDF")
        input.use { from -> to.outputStream().use { from.copyTo(it) } }
        Unit
    }

    private companion object {
        const val READ = Intent.FLAG_GRANT_READ_URI_PERMISSION
    }
}
