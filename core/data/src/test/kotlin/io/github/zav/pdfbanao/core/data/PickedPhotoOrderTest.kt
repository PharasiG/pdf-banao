package io.github.zav.pdfbanao.core.data

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** How photos from Android's older file picker are put in page order (question 11). */
class PickedPhotoOrderTest {
    private val india = ZoneId.of("Asia/Kolkata")

    private fun millis(instant: String) = Instant.parse(instant).toEpochMilli()

    // When a photo was taken, from its EXIF

    @Test
    fun anExifTimeWithoutATimeZoneIsThePhonesTime() {
        assertEquals(
            millis("2026-11-16T05:00:00Z"),
            takenAt("2026:11:16 10:30:00", subSeconds = null, offset = null, zone = india),
        )
    }

    @Test
    fun anExifTimeWithATimeZoneUsesIt() {
        assertEquals(
            millis("2026-11-16T10:30:00Z"),
            takenAt("2026:11:16 10:30:00", subSeconds = null, offset = "+00:00", zone = india),
        )
    }

    @Test
    fun theSubSecondsAreParts() {
        val second = millis("2026-11-16T05:00:00Z")

        assertEquals(second + 500, takenAt("2026:11:16 10:30:00", "5", null, india))
        assertEquals(second + 120, takenAt("2026:11:16 10:30:00", "12", null, india))
        assertEquals(second + 123, takenAt("2026:11:16 10:30:00", "123456", null, india))
        assertEquals(second, takenAt("2026:11:16 10:30:00", "", null, india))
    }

    @Test
    fun aMissingOrEmptyDateIsNoTime() {
        assertNull(takenAt(null, subSeconds = null, offset = null, zone = india))
        assertNull(takenAt("0000:00:00 00:00:00", subSeconds = null, offset = null, zone = india))
        assertNull(takenAt("    :  :     :  :  ", subSeconds = null, offset = null, zone = india))
    }

    @Test
    fun aBrokenTimeZoneIsThePhonesTime() {
        assertEquals(
            millis("2026-11-16T05:00:00Z"),
            takenAt("2026:11:16 10:30:00", subSeconds = null, offset = "India", zone = india),
        )
    }

    @Test
    fun aMarkedPhotoReadsBackTheSameTime() {
        // The same format markTakenAt writes ("PDF to photos").
        val taken = millis("2026-11-16T05:00:00.250Z")

        assertEquals(taken, takenAt("2026:11:16 10:30:00", "250", "+05:30", india))
    }

    // The order

    @Test
    fun photosComeOldestFirst() {
        val times = mapOf(
            "newest" to PhotoTime(takenAt = 3_000, changedAt = 3_000),
            "oldest" to PhotoTime(takenAt = 1_000, changedAt = 9_000),
            "middle" to PhotoTime(takenAt = 2_000, changedAt = 2_000),
        )

        assertEquals(
            listOf("oldest", "middle", "newest"),
            oldestFirst(listOf("newest", "oldest", "middle"), times::getValue),
        )
    }

    @Test
    fun aPhotoWithoutAnExifDateGoesByWhenItsFileChanged() {
        // Like a photo from WhatsApp, which has no EXIF date.
        val times = mapOf(
            "camera" to PhotoTime(takenAt = 2_000, changedAt = 2_000),
            "whatsApp" to PhotoTime(takenAt = null, changedAt = 1_000),
        )

        assertEquals(
            listOf("whatsApp", "camera"),
            oldestFirst(listOf("camera", "whatsApp"), times::getValue),
        )
    }

    @Test
    fun photosTakenAtTheSameMomentGoByWhenTheirFilesChanged() {
        val times = mapOf(
            "second" to PhotoTime(takenAt = 1_000, changedAt = 1_200),
            "first" to PhotoTime(takenAt = 1_000, changedAt = 1_100),
        )

        assertEquals(
            listOf("first", "second"),
            oldestFirst(listOf("second", "first"), times::getValue),
        )
    }

    @Test
    fun photosWithNoTimeGoLastInTheOrderTheyCame() {
        val times = mapOf(
            "unknown1" to PhotoTime(takenAt = null, changedAt = null),
            "dated" to PhotoTime(takenAt = 5_000, changedAt = null),
            "unknown2" to PhotoTime(takenAt = null, changedAt = null),
        )

        assertEquals(
            listOf("dated", "unknown1", "unknown2"),
            oldestFirst(listOf("unknown1", "dated", "unknown2"), times::getValue),
        )
    }
}
