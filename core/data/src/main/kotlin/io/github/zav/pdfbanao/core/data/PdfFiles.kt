package io.github.zav.pdfbanao.core.data

import android.content.ContentResolver
import android.content.Context
import android.provider.OpenableColumns
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import javax.inject.Inject

/** What a PDF in My PDFs is like on the phone now: its name and size, as the Files app shows them. */
data class PdfFileState(
    val name: String,
    val sizeBytes: Long,
)

/** Looks at the PDF files behind My PDFs (PRD F9), for files deleted or renamed outside the app. */
interface PdfFiles {
    /** The file at [uri] as it is now, or null if it is gone or the app may no longer open it. */
    suspend fun stateOf(uri: String): PdfFileState?
}

/**
 * [PdfFiles] through Android's content addresses. Opening the file first finds deleted files on
 * every Android version (Android 8 and 9's own files still answer questions about a deleted file).
 */
internal class ContentResolverPdfFiles @Inject constructor(
    @ApplicationContext context: Context,
) : PdfFiles {
    private val contentResolver: ContentResolver = context.contentResolver

    override suspend fun stateOf(uri: String): PdfFileState? {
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
        if (!isThere) return null
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return contentResolver.query(address, columns, null, null, null)?.use { row ->
            if (!row.moveToFirst()) return@use null
            val name = row.getString(0)
            val size = row.getLong(1)
            if (name.isNullOrBlank()) null else PdfFileState(name, size)
        }
    }
}
