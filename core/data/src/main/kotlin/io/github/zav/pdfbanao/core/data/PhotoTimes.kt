package io.github.zav.pdfbanao.core.data

import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Writes [takenAt] (milliseconds) into the JPEG [photo] as the moment it was taken (EXIF "date
 * time original", with its milliseconds and time zone). Android's MediaStore reads the Gallery's
 * "date taken" from there: it ignores a date the app gives it (found on the emulator, decision
 * 027). Galleries sort by it, so the pages show in order.
 *
 * Only for ordering, so a photo that can't be marked is left as it is.
 */
internal fun markTakenAt(
    photo: File,
    takenAt: Long,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val time = Instant.ofEpochMilli(takenAt).atZone(zone)
    try {
        ExifInterface(photo).apply {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, DATE_TIME.format(time))
            setAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, MILLIS.format(time))
            setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, OFFSET.format(time))
            saveAttributes()
        }
    } catch (_: IOException) {
        // Not a JPEG this can change: the photo is fine without it.
    }
}

/** EXIF's own way of writing a date and time: "2026:11:16 10:30:00". */
private val DATE_TIME = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.ROOT)
private val MILLIS = DateTimeFormatter.ofPattern("SSS", Locale.ROOT)

/** The time zone, like "+05:30". */
private val OFFSET = DateTimeFormatter.ofPattern("xxx", Locale.ROOT)
