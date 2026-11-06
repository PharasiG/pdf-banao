package io.github.zav.pdfbanao.core.data

import android.content.Context
import android.media.MediaScannerConnection
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * [PdfFolder] for Android 8 and 9, which have no MediaStore folders for documents. The app writes
 * the file itself, which needs the storage permission (`WRITE_EXTERNAL_STORAGE`, only asked for on
 * these versions; see [StoragePermission]).
 *
 * The PDF is first written under a hidden name, then renamed, so no half-written PDF appears.
 * Other apps open it through the app's FileProvider.
 *
 * @param folder `Documents/PDF Banao` on the phone's storage.
 * @param fileProviderAuthority the FileProvider in this module's AndroidManifest.xml.
 */
internal class LegacyPdfFolder(
    private val context: Context,
    private val folder: File,
    private val fileProviderAuthority: String,
) : PdfFolder {
    override suspend fun save(
        file: File,
        name: String,
    ): SavedPdf = withContext(Dispatchers.IO) {
        require(name.isNotEmpty()) { "The name must not be empty" }
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Could not make the folder")
        val fileName = PdfNames.unique(name, folder.list().orEmpty().asList()) + PdfNames.EXTENSION
        val target = File(folder, fileName)
        // Starts with a dot, so the Files app and the media scanner skip it.
        val unfinished = File(folder, ".$fileName.part")
        try {
            file.copyTo(unfinished, overwrite = true)
            ensureActive()
            // Fails instead of replacing a file that appeared with the same name in the meantime.
            Files.move(unfinished.toPath(), target.toPath())
        } finally {
            // Nothing to delete once it was renamed.
            unfinished.delete()
        }
        // Lets other apps (like galleries and file pickers) know about the new file.
        MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(PDF_MIME_TYPE), null)
        SavedPdf(
            uri = FileProvider.getUriForFile(context, fileProviderAuthority, target).toString(),
            fileName = fileName,
            sizeBytes = target.length(),
        )
    }
}
