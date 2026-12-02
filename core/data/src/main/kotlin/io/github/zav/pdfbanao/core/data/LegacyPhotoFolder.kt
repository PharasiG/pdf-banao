package io.github.zav.pdfbanao.core.data

import android.content.Context
import android.media.MediaScannerConnection
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * [PhotoFolder] for Android 8 and 9, which have no MediaStore folders. The app writes the files
 * itself, which needs the storage permission (`WRITE_EXTERNAL_STORAGE`, only asked for on these
 * versions; see [StoragePermission]).
 *
 * Each photo is first written under a hidden name; they all get their real names at the end, so
 * the Gallery never shows half the photos. Other apps open them through the app's FileProvider.
 *
 * @param root `Pictures/PDF Banao` on the phone's storage.
 * @param fileProviderAuthority the FileProvider in this module's AndroidManifest.xml.
 * @param now the phone's clock, in milliseconds: when the photos are marked as taken.
 */
internal class LegacyPhotoFolder(
    private val context: Context,
    private val root: File,
    private val fileProviderAuthority: String,
    private val now: () -> Long = System::currentTimeMillis,
) : PhotoFolder {
    override suspend fun saveAll(
        folderName: String,
        make: suspend (keeper: PhotoKeeper) -> Unit,
    ): SavedPhotos = withContext(Dispatchers.IO) {
        require(folderName.isNotEmpty()) { "The folder needs a name" }
        if (!root.isDirectory && !root.mkdirs()) throw IOException("Could not make the folder")
        val uniqueName = PdfNames.unique(folderName, root.list().orEmpty().asList(), extension = "")
        val folder = File(root, uniqueName)
        if (!folder.mkdir()) throw IOException("Could not make the folder")
        // Each photo's hidden file, then its real one.
        val kept = mutableListOf<Pair<File, File>>()
        val finished = mutableListOf<File>()
        var isDone = false
        val startTime = now()
        try {
            make { photo, name ->
                // Starts with a dot, so the Gallery and the media scanner skip it. Ends with
                // ".jpg", as newer Android versions allow only photos in Pictures.
                val hidden = File(folder, ".$name.part$JPEG_EXTENSION")
                kept += hidden to File(folder, name + JPEG_EXTENSION)
                photo.copyTo(hidden, overwrite = true)
                markTakenAt(hidden, takenAt(startTime, kept.lastIndex))
            }
            ensureActive()
            // All are made: they show up together, even if Cancel comes now.
            withContext(NonCancellable) {
                kept.forEachIndexed { index, (hidden, target) ->
                    // Fails instead of replacing a file that appeared with the same name.
                    Files.move(hidden.toPath(), target.toPath())
                    finished += target
                    // For galleries that sort by the file's time instead.
                    target.setLastModified(takenAt(startTime, index))
                }
            }
            isDone = true
        } finally {
            if (!isDone) {
                // Failed or cancelled: nothing stays, and the empty folder goes too.
                withContext(NonCancellable) {
                    kept.forEach { (hidden, target) ->
                        hidden.delete()
                        target.delete()
                    }
                    folder.delete()
                }
            }
        }
        // Lets the Gallery and other apps know about the new photos.
        val paths = finished.map(File::getPath).toTypedArray()
        MediaScannerConnection.scanFile(context, paths, Array(paths.size) { JPEG_MIME_TYPE }, null)
        SavedPhotos(
            folderName = uniqueName,
            uris = finished.map {
                FileProvider.getUriForFile(context, fileProviderAuthority, it).toString()
            },
        )
    }

    override suspend fun saveInto(
        folderName: String,
        photo: File,
        name: String,
    ): SavedPhotos = withContext(Dispatchers.IO) {
        require(folderName.isNotEmpty()) { "The folder needs a name" }
        val folder = File(root, folderName)
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Could not make the folder")
        val fileName = PdfNames.unique(name, folder.list().orEmpty().asList(), JPEG_EXTENSION)
        val target = File(folder, fileName + JPEG_EXTENSION)
        // Hidden while it is copied, then given its real name, like saveAll.
        val hidden = File(folder, ".$fileName.part$JPEG_EXTENSION")
        var isDone = false
        try {
            photo.copyTo(hidden, overwrite = true)
            markTakenAt(hidden, now())
            withContext(NonCancellable) { Files.move(hidden.toPath(), target.toPath()) }
            isDone = true
        } finally {
            if (!isDone) withContext(NonCancellable) { hidden.delete() }
        }
        MediaScannerConnection.scanFile(
            context,
            arrayOf(target.path),
            arrayOf(JPEG_MIME_TYPE),
            null,
        )
        SavedPhotos(
            folderName = folderName,
            uris = listOf(
                FileProvider.getUriForFile(context, fileProviderAuthority, target).toString(),
            ),
        )
    }
}
