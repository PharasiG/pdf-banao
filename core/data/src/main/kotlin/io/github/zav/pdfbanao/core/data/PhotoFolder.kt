package io.github.zav.pdfbanao.core.data

import java.io.File

/**
 * The phone's `Pictures/PDF Banao` folder, where "PDF to photos" saves its photos (PRD F16,
 * docs/ARCHITECTURE.md §5). Each time gets a folder of its own, `Pictures/PDF Banao/<name>/`, so
 * the Gallery shows the photos together, as an album called "<name>" (decision 027).
 */
interface PhotoFolder {
    /**
     * Makes the folder `Pictures/PDF Banao/[folderName]/` ("[folderName] (1)" … if the app already
     * has one with that name) and calls [make] with a [PhotoKeeper], which copies each finished
     * JPEG into it, hidden. When [make] is done, all the photos show up at once (in the Gallery
     * too), the first one kept as the newest, so galleries that show the newest first show them
     * in page order. If [make] fails or is cancelled, the photos kept so far are deleted and
     * nothing shows up.
     *
     * @param folderName a [PdfNames.clean]ed name. Must not be empty.
     */
    suspend fun saveAll(
        folderName: String,
        make: suspend (keeper: PhotoKeeper) -> Unit,
    ): SavedPhotos

    /**
     * Copies the finished JPEG [photo] into `Pictures/PDF Banao/[folderName]/` as "[name].jpg"
     * ("[name] (1).jpg" … if the app already has one with that name there). Unlike [saveAll], the
     * folder is used again if it is there, so all the photos of one tool show in one Gallery album
     * ("Make photo smaller", task 5b.6). [photo] can be deleted afterwards.
     *
     * @return the saved photo, with the folder's name.
     */
    suspend fun saveInto(
        folderName: String,
        photo: File,
        name: String,
    ): SavedPhotos
}

/** Copies the photos [PhotoFolder.saveAll] makes into the folder. */
fun interface PhotoKeeper {
    /**
     * Copies the finished JPEG [photo] into the folder as "[name].jpg", marked with when it was
     * "taken" (which may change [photo] too). [photo] can be deleted afterwards.
     *
     * @param name a name not used before in this folder, without ".jpg".
     */
    suspend fun keep(
        photo: File,
        name: String,
    )
}

/** Photos [PhotoFolder.saveAll] saved. */
data class SavedPhotos(
    /** The folder's name inside `Pictures/PDF Banao`, like "Bills" or "Bills (1)". */
    val folderName: String,
    /**
     * Where each photo is (a `content://` URI, as text), in the order they were kept. Other apps
     * can open them when the app shares them.
     */
    val uris: List<String>,
)

/** The folder's name inside `Pictures`. Not translated: it is a real folder name. */
internal const val PHOTO_FOLDER_NAME = "PDF Banao"

/** The type of file Android and other apps see for a photo. */
const val JPEG_MIME_TYPE = "image/jpeg"

/** The end of every photo's file name. */
internal const val JPEG_EXTENSION = ".jpg"

/**
 * When the photo kept as number [index] (from 0) is marked as taken, for photos saved at
 * [startTime]: 1 second apart, the first kept the newest, so galleries, which show the newest
 * first, show them in page order.
 */
internal fun takenAt(
    startTime: Long,
    index: Int,
): Long = startTime - index * PHOTO_TIME_STEP_MILLIS

private const val PHOTO_TIME_STEP_MILLIS = 1_000L
