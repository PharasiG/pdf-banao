package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.image.UnreadablePhotoException
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import io.github.zav.pdfbanao.core.pdf.PdfPasswordNotUsableException
import java.io.FileNotFoundException
import java.io.IOException
import org.junit.Assert.assertEquals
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
    fun outOfMemoryIsTooLargeForPhone() {
        assertEquals(AppError.TooLargeForPhone, OutOfMemoryError().toAppError())
    }

    @Test
    fun anythingElseIsUnknown() {
        assertEquals(AppError.Unknown, IOException("Something odd").toAppError())
        assertEquals(AppError.Unknown, IllegalStateException().toAppError())
    }
}
