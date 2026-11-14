package io.github.zav.pdfbanao.core.data

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * [PdfFolder] for Android 10 and newer: saves through Android's MediaStore, which needs no
 * permission for the app's own files (docs/ARCHITECTURE.md §5).
 *
 * The new file is "pending" while it is written, so other apps (like the Files app) can't see it
 * yet. It becomes visible only when it is complete.
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal class MediaStorePdfFolder(
    private val resolver: ContentResolver,
) : PdfFolder {
    private val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    override suspend fun save(
        file: File,
        name: String,
    ): SavedPdf = withContext(Dispatchers.IO) {
        require(name.isNotEmpty()) { "The name must not be empty" }
        val fileName = PdfNames.unique(name, takenFileNames()) + PdfNames.EXTENSION
        val uri = resolver.insert(collection, pendingFile(fileName))
            ?: throw IOException("Android did not make the new file")
        var isPublished = false
        try {
            val output = resolver.openOutputStream(uri, "w")
                ?: throw IOException("Could not write the new file")
            output.use { out -> file.inputStream().use { it.copyTo(out) } }
            ensureActive()
            val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            if (resolver.update(uri, published, null, null) != 1) {
                throw IOException("Could not finish the new file")
            }
            isPublished = true
        } finally {
            // Failed or cancelled: remove the hidden, unfinished file.
            // NonCancellable: after Cancel, this clean-up must still run.
            if (!isPublished) withContext(NonCancellable) { resolver.delete(uri, null, null) }
        }
        SavedPdf(
            uri = uri.toString(),
            // Android may still have changed the name, if a file the app can't see has it.
            fileName = fileNameOf(uri) ?: fileName,
            sizeBytes = file.length(),
        )
    }

    override suspend fun rename(
        uri: String,
        name: String,
    ): SavedPdf = withContext(Dispatchers.IO) {
        require(name.isNotEmpty()) { "The name must not be empty" }
        val address = uri.toUri()
        val oldName = fileNameOf(address) ?: throw FileNotFoundException("The PDF is gone")
        // The PDF's own name doesn't count as taken: "Bills" can become "bills".
        val taken = takenFileNames() - oldName
        val fileName = PdfNames.unique(name, taken) + PdfNames.EXTENSION
        if (fileName != oldName) {
            val renamed = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            }
            if (resolver.update(address, renamed, null, null) != 1) {
                throw IOException("Could not change the name")
            }
        }
        SavedPdf(uri = uri, fileName = fileNameOf(address) ?: fileName, sizeBytes = sizeOf(address))
    }

    override suspend fun delete(uri: String) {
        withContext(Dispatchers.IO) { resolver.delete(uri.toUri(), null, null) }
    }

    private fun sizeOf(uri: Uri): Long = resolver.query(
        uri,
        arrayOf(MediaStore.MediaColumns.SIZE),
        null,
        null,
        null,
    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L } ?: 0L

    private fun pendingFile(fileName: String) = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
        put(MediaStore.MediaColumns.MIME_TYPE, PDF_MIME_TYPE)
        put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_PATH)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }

    /**
     * The names of the PDFs already in the folder. Android shows the app only its own files there,
     * which is enough: for other files with the same name, Android picks a free name by itself.
     */
    private fun takenFileNames(): List<String> = resolver.query(
        collection,
        arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
        "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
        arrayOf(RELATIVE_PATH),
        null,
    )?.use { cursor ->
        buildList {
            while (cursor.moveToNext()) cursor.getString(0)?.let(::add)
        }
    }.orEmpty()

    private fun fileNameOf(uri: Uri): String? = resolver.query(
        uri,
        arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    private companion object {
        /** "Documents/PDF Banao/". MediaStore keeps folder paths with a "/" at the end. */
        val RELATIVE_PATH = "${Environment.DIRECTORY_DOCUMENTS}/$PDF_FOLDER_NAME/"
    }
}
