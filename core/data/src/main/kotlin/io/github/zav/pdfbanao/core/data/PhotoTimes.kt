package io.github.zav.pdfbanao.core.data

import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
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

/**
 * The moment a photo was taken (milliseconds), from its EXIF "date time original" or, if that is
 * missing, "date time digitized". Null if the photo has neither.
 */
internal fun ExifInterface.takenAt(zone: ZoneId = ZoneId.systemDefault()): Long? = takenAt(
    dateTime = getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),
    subSeconds = getAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL),
    offset = getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL),
    zone = zone,
) ?: takenAt(
    dateTime = getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED),
    subSeconds = getAttribute(ExifInterface.TAG_SUBSEC_TIME_DIGITIZED),
    offset = getAttribute(ExifInterface.TAG_OFFSET_TIME_DIGITIZED),
    zone = zone,
)

/**
 * The moment (milliseconds) EXIF's [dateTime] ("2026:11:16 10:30:00") stands for, with its
 * [subSeconds] ("123" or "5") and its time zone [offset] ("+05:30") when the photo has them. Many
 * cameras write no time zone: the time is then taken as the phone's [zone], as the Gallery does.
 * Null if [dateTime] is missing or isn't a date (some cameras write "0000:00:00 00:00:00").
 */
internal fun takenAt(
    dateTime: String?,
    subSeconds: String?,
    offset: String?,
    zone: ZoneId,
): Long? {
    val localTime = dateTime?.let(::exifDateTime) ?: return null
    val photoZone = offset?.let(::exifOffset) ?: zone
    // "5" means half a second, "123456" a bit more than 0.123 seconds.
    val millis = subSeconds?.trim()?.takeWhile(Char::isDigit)?.take(3)?.padEnd(3, '0')
        ?.toLongOrNull() ?: 0L
    return localTime.atZone(photoZone).toInstant().toEpochMilli() + millis
}

private fun exifDateTime(text: String): LocalDateTime? = try {
    LocalDateTime.parse(text.trim(), DATE_TIME)
} catch (_: DateTimeParseException) {
    null
}

private fun exifOffset(text: String): ZoneOffset? = try {
    text.trim().takeIf { it.isNotEmpty() }?.let(ZoneOffset::of)
} catch (_: DateTimeException) {
    null
}

/** EXIF's own way of writing a date and time: "2026:11:16 10:30:00". */
private val DATE_TIME = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.ROOT)
private val MILLIS = DateTimeFormatter.ofPattern("SSS", Locale.ROOT)

/** The time zone, like "+05:30". */
private val OFFSET = DateTimeFormatter.ofPattern("xxx", Locale.ROOT)
