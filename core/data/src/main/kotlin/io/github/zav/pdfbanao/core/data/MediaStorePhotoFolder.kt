package io.github.zav.pdfbanao.core.data

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * [PhotoFolder] for Android 10 and newer: saves through Android's MediaStore, which needs no
 * permission for the app's own photos (docs/ARCHITECTURE.md §5).
 *
 * Each photo is "pending" while the others are made, so the Gallery can't see it yet. They all
 * become visible at the end.
 *
 * @param now the phone's clock, in milliseconds: when the photos are marked as taken.
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal class MediaStorePhotoFolder(
    private val resolver: ContentResolver,
    private val now: () -> Long = System::currentTimeMillis,
) : PhotoFolder {
    private val collection = MediaStore.Images.Media.getContentUri(
        MediaStore.VOLUME_EXTERNAL_PRIMARY,
    )

    override suspend fun saveAll(
        folderName: String,
        make: suspend (keeper: PhotoKeeper) -> Unit,
    ): SavedPhotos = withContext(Dispatchers.IO) {
        require(folderName.isNotEmpty()) { "The folder needs a name" }
        val uniqueName = PdfNames.unique(folderName, takenFolderNames(), extension = "")
        val relativePath = "$ROOT_PATH$uniqueName/"
        val startTime = now()
        val kept = mutableListOf<Uri>()
        var isPublished = false
        try {
            make { photo, name ->
                kept +=
                    keep(photo, name + JPEG_EXTENSION, relativePath, takenAt(startTime, kept.size))
            }
            ensureActive()
            // All are made: they show up together, even if Cancel comes now.
            withContext(NonCancellable) { kept.forEach(::publish) }
            isPublished = true
        } finally {
            // Failed or cancelled: remove every photo kept so far, hidden or not.
            // NonCancellable: after Cancel, this clean-up must still run.
            if (!isPublished) {
                withContext(NonCancellable) {
                    kept.forEach { resolver.delete(it, null, null) }
                    deleteFolderIfEmpty(uniqueName)
                }
            }
        }
        SavedPhotos(folderName = uniqueName, uris = kept.map(Uri::toString))
    }

    override suspend fun saveInto(
        folderName: String,
        photo: File,
        name: String,
    ): SavedPhotos = withContext(Dispatchers.IO) {
        require(folderName.isNotEmpty()) { "The folder needs a name" }
        val relativePath = "$ROOT_PATH$folderName/"
        val fileName = PdfNames.unique(name, takenFileNames(relativePath), JPEG_EXTENSION)
        val uri = keep(photo, fileName + JPEG_EXTENSION, relativePath, now())
        var isPublished = false
        try {
            withContext(NonCancellable) { publish(uri) }
            isPublished = true
        } finally {
            if (!isPublished) withContext(NonCancellable) { resolver.delete(uri, null, null) }
        }
        SavedPhotos(folderName = folderName, uris = listOf(uri.toString()))
    }

    /** The names of the app's photos in the folder [relativePath] ("Pictures/PDF Banao/…/"). */
    private fun takenFileNames(relativePath: String): List<String> = resolver.query(
        collection,
        arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
        "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
        arrayOf(relativePath),
        null,
    )?.use { cursor ->
        buildList { while (cursor.moveToNext()) cursor.getString(0)?.let(::add) }
    }.orEmpty()

    /**
     * Marks [photo] as taken at [takenAt] and copies it into a new, hidden ("pending") photo; the
     * address of that photo.
     */
    private fun keep(
        photo: File,
        fileName: String,
        relativePath: String,
        takenAt: Long,
    ): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, JPEG_MIME_TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        // MediaStore ignores a "date taken" given here: it reads the photo's own (EXIF).
        markTakenAt(photo, takenAt)
        val uri = resolver.insert(collection, values)
            ?: throw IOException("Android did not make the new photo")
        var isWritten = false
        try {
            val output = resolver.openOutputStream(uri, "w")
                ?: throw IOException("Could not write the new photo")
            output.use { out -> photo.inputStream().use { it.copyTo(out) } }
            isWritten = true
        } finally {
            if (!isWritten) resolver.delete(uri, null, null)
        }
        return uri
    }

    private fun publish(uri: Uri) {
        val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        if (resolver.update(uri, published, null, null) != 1) {
            throw IOException("Could not finish the new photo")
        }
    }

    /**
     * The names of the folders in `Pictures/PDF Banao` that have the app's photos. Android shows
     * the app only its own photos, which is enough: a folder with only other apps' files is shared,
     * and Android picks free names for the photos by itself.
     */
    private fun takenFolderNames(): Set<String> = resolver.query(
        collection,
        arrayOf(MediaStore.MediaColumns.RELATIVE_PATH),
        "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
        arrayOf("$ROOT_PATH%"),
        null,
    )?.use { cursor ->
        buildSet {
            while (cursor.moveToNext()) {
                val path = cursor.getString(0) ?: continue
                if (path.startsWith(ROOT_PATH, ignoreCase = true)) {
                    add(path.substring(ROOT_PATH.length).substringBefore('/'))
                }
            }
        }
    }.orEmpty()

    /**
     * Android 11 and newer: removes the folder Android made for the photos, if nothing is left in
     * it (after a problem or Cancel), so the Files app shows no empty folder. Android 10 doesn't
     * let the app do this; the empty folder is harmless there.
     */
    private fun deleteFolderIfEmpty(folderName: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        // The way to find the Pictures folder as a file; MediaStore has no folders.
        @Suppress("DEPRECATION")
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        // Deletes only an empty folder.
        File(pictures, "$PHOTO_FOLDER_NAME/$folderName").delete()
    }

    private companion object {
        /** "Pictures/PDF Banao/". MediaStore keeps folder paths with a "/" at the end. */
        val ROOT_PATH = "${Environment.DIRECTORY_PICTURES}/$PHOTO_FOLDER_NAME/"
    }
}
