package io.github.zav.pdfbanao.core.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * The page order of photos the user picked ("Photos to PDF", "Add photos"; owner's answer to
 * question 11, decision 030).
 *
 * Android's photo picker, and Google Play's copy of it on older phones, gives the photos in the
 * order the user tapped them (PRD F1). Phones without either (some Android 8–10 phones) get
 * Android's file picker instead, which gives them in its own list order, usually newest first.
 * There the photos are put in the order they were taken, oldest first: pages photographed one after
 * another come out in page order.
 */
interface PickedPhotoOrder {
    /** True when the phone's picker gives the photos in the order the user tapped them. */
    val keepsTapOrder: Boolean

    /**
     * The picked [photoUris] in page order: as they came if [keepsTapOrder] (then at once),
     * otherwise oldest first.
     */
    suspend fun inPageOrder(photoUris: List<String>): List<String>
}

/**
 * [PickedPhotoOrder] by the time each photo was taken, as the Gallery shows it: the photo's own
 * EXIF date, or else the time the file was last changed (photos from WhatsApp have no EXIF date).
 */
internal class DateTakenPhotoOrder @Inject constructor(
    @ApplicationContext private val context: Context,
) : PickedPhotoOrder {
    // androidx asks the same question to choose which picker to open.
    override val keepsTapOrder: Boolean by lazy {
        ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)
    }

    override suspend fun inPageOrder(photoUris: List<String>): List<String> =
        if (keepsTapOrder) photoUris else byTimeTaken(photoUris)

    /** [photoUris] oldest first (see [oldestFirst]), whichever picker the phone has. */
    internal suspend fun byTimeTaken(photoUris: List<String>): List<String> {
        if (photoUris.size < 2) return photoUris
        return withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val zone = ZoneId.systemDefault()
            val times = photoUris.distinct().associateWith { photoUri ->
                ensureActive()
                resolver.timeOf(photoUri.toUri(), zone)
            }
            oldestFirst(photoUris) { times.getValue(it) }
        }
    }
}

/** When a photo was taken (from its EXIF) and when its file last changed, in milliseconds. */
internal data class PhotoTime(
    val takenAt: Long?,
    val changedAt: Long?,
)

/**
 * [photoUris] sorted by when each was taken (or else last changed), oldest first; the time it last
 * changed decides between photos taken at the same moment. Photos with no time at all go last, in
 * the order they came.
 */
internal fun oldestFirst(
    photoUris: List<String>,
    timeOf: (photoUri: String) -> PhotoTime,
): List<String> = photoUris.sortedWith(
    compareBy<String, Long?>(nullsLast<Long>()) { timeOf(it).run { takenAt ?: changedAt } }
        .thenBy(nullsLast<Long>()) { timeOf(it).changedAt },
)

private fun ContentResolver.timeOf(
    photo: Uri,
    zone: ZoneId,
) = PhotoTime(
    takenAt = exifTakenAt(photo, zone),
    changedAt = lastChangedAt(photo),
)

/** The EXIF time the photo was taken, or null if it has none or can't be read. */
private fun ContentResolver.exifTakenAt(
    photo: Uri,
    zone: ZoneId,
): Long? = try {
    openInputStream(photo)?.use { ExifInterface(it).takenAt(zone) }
} catch (_: IOException) {
    null
} catch (_: SecurityException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

/** When the file last changed, as Android's file picker knows it, or null if it doesn't say. */
private fun ContentResolver.lastChangedAt(photo: Uri): Long? = try {
    query(photo, arrayOf(LAST_MODIFIED), null, null, null)?.use { row ->
        // An app may leave out a column it doesn't have.
        val column = row.getColumnIndex(LAST_MODIFIED)
        if (column >= 0 && row.moveToFirst() && !row.isNull(column)) {
            row.getLong(column).takeIf { it > 0 }
        } else {
            null
        }
    }
} catch (_: SecurityException) {
    null
} catch (_: IllegalArgumentException) {
    // A photo whose app has no such column.
    null
} catch (_: UnsupportedOperationException) {
    null
}

private const val LAST_MODIFIED = DocumentsContract.Document.COLUMN_LAST_MODIFIED
