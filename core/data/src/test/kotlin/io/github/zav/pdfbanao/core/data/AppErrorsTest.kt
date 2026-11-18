package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.image.UnreadablePhotoException
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import io.github.zav.pdfbanao.core.pdf.PdfPasswordNotUsableException
import io.github.zav.pdfbanao.core.pdf.UnreadablePdfException
import java.io.FileNotFoundException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppErrorsTest {
    @Test
    fun aSizeLimitThatCantBeReachedSaysHowSmallItCanGet() {
        val error = TargetSizeNotReachedException(targetBytes = 200_000, smallestBytes = 260_000)

        assertEquals(
            AppError.TargetSizeNotReached(targetBytes = 200_000, smallestBytes = 260_000),
            error.toAppError(),
        )
    }

    @Test
    fun aSizeThatMakePdfSmallerCantReachSaysSo() {
        val error = TargetSizeNotReachedException(200_000, 260_000, fromPhotos = false)

        assertEquals(
            AppError.TargetSizeNotReached(200_000, 260_000, fromPhotos = false),
            error.toAppError(),
        )
    }

    @Test
    fun aPdfThatCantBeMadeSmallerSaysWhetherMuchSmallerMayHelp() {
        assertEquals(
            AppError.NotMadeSmaller(canTryMuchSmaller = true),
            NotMadeSmallerException(canTryMuchSmaller = true).toAppError(),
        )
        assertEquals(
            AppError.NotMadeSmaller(canTryMuchSmaller = false),
            NotMadeSmallerException(canTryMuchSmaller = false).toAppError(),
        )
    }

    @Test
    fun passwordsSayWhatIsWrongWithThem() {
        assertEquals(AppError.WrongPassword, PdfPasswordException(wasWrong = true).toAppError())
        assertEquals(AppError.PdfLocked, PdfPasswordException(wasWrong = false).toAppError())
        assertEquals(
            AppError.PasswordNotUsable,
            PdfPasswordNotUsableException(
                IllegalArgumentException("Prohibited character"),
            ).toAppError(),
        )
    }

    @Test
    fun missingFileIsFileNotFound() {
        assertEquals(AppError.FileNotFound, FileNotFoundException("gone").toAppError())
    }

    @Test
    fun lostPermissionIsFileNotFound() {
        // What Android throws when the photo picker's access has ended (decision 004).
        val error = SecurityException("Permission Denial: opening provider")

        assertEquals(AppError.FileNotFound, error.toAppError())
    }

    @Test
    fun brokenPhotoIsUnreadablePhoto() {
        assertEquals(AppError.UnreadablePhoto, UnreadablePhotoException("bad").toAppError())
    }

    @Test
    fun fullPhoneIsStorageFull() {
        val error = IOException("write failed: ENOSPC (No space left on device)")

        assertEquals(AppError.StorageFull, error.toAppError())
    }

    @Test
    fun fullPhoneIsFoundInTheCause() {
        val error = IOException("Could not save", IOException("write failed: ENOSPC"))

        assertEquals(AppError.StorageFull, error.toAppError())
    }

    @Test
    fun fileThatCantBeMadeOnAFullPhoneIsStorageFull() {
        val error = FileNotFoundException("/cache/work/1/output.pdf: open failed: ENOSPC")

        assertEquals(AppError.StorageFull, error.toAppError())
    }

    @Test
    fun aFullPhoneSaidOnlyInWordsIsStorageFull() {
        assertEquals(AppError.StorageFull, IOException("No space left on device").toAppError())
    }

    @Test
    fun aFullDatabaseIsStorageFull() {
        // What Android's database (My PDFs, MediaStore) says when the phone is full.
        val error = IllegalStateException("database or disk is full (code 13 SQLITE_FULL)")

        assertEquals(AppError.StorageFull, error.toAppError())
    }

    @Test
    fun aFileErrorThatDoesntSayWhyIsStorageFullOnlyOnANearlyFullPhone() {
        val error = IOException("Android did not make the new file")

        assertEquals(AppError.StorageFull, error.toAppError(isStorageLow = { true }))
        assertEquals(AppError.Unknown, error.toAppError(isStorageLow = { false }))
        // Other problems keep their own message, even on a nearly full phone.
        assertEquals(AppError.Unknown, IllegalStateException().toAppError(isStorageLow = { true }))
        assertEquals(
            AppError.NotAPdf,
            UnreadablePdfException(IOException("bad")).toAppError(isStorageLow = { true }),
        )
    }

    @Test
    fun aPhoneIsNearlyFullTheWayAndroidSaysIt() {
        // Less than 5% free, or less than 500 MB on a big phone.
        assertTrue(isStorageLow(freeBytes = 150 * MB, totalBytes = 4_000 * MB))
        assertFalse(isStorageLow(freeBytes = 250 * MB, totalBytes = 4_000 * MB))
        assertTrue(isStorageLow(freeBytes = 450 * MB, totalBytes = 64_000 * MB))
        assertFalse(isStorageLow(freeBytes = 600 * MB, totalBytes = 64_000 * MB))
        // Size unknown: not "full".
        assertFalse(isStorageLow(freeBytes = 0, totalBytes = 0))
    }

    @Test
    fun outOfMemoryIsTooLargeForPhone() {
        assertEquals(AppError.TooLargeForPhone, OutOfMemoryError().toAppError())
    }

    @Test
    fun anythingElseIsUnknown() {
        assertEquals(AppError.Unknown, IOException("Something odd").toAppError())
        assertEquals(AppError.Unknown, IllegalStateException().toAppError())
    }

    private companion object {
        const val MB = 1024L * 1024
    }
}
