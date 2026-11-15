package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.image.UnreadablePhotoException
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import io.github.zav.pdfbanao.core.pdf.PdfPasswordNotUsableException
import io.github.zav.pdfbanao.core.pdf.UnreadablePdfException
import java.io.FileNotFoundException

/**
 * Turns an error from a job into the simple [AppError] the user is told about
 * (docs/ARCHITECTURE.md §7). Errors the app doesn't know become [AppError.Unknown].
 */
internal fun Throwable.toAppError(): AppError = when {
    // First: when the phone is full, making a new file can fail as "file not found".
    isStorageFull() -> AppError.StorageFull

    this is OutOfMemoryError -> AppError.TooLargeForPhone

    // SecurityException: the app is no longer allowed to open the photo (see decision 004).
    this is FileNotFoundException || this is SecurityException -> AppError.FileNotFound

    this is UnreadablePhotoException -> AppError.UnreadablePhoto

    this is PdfPasswordException -> if (wasWrong) AppError.WrongPassword else AppError.PdfLocked

    this is PdfPasswordNotUsableException -> AppError.PasswordNotUsable

    this is UnreadablePdfException -> AppError.NotAPdf

    this is TargetSizeNotReachedException -> AppError.TargetSizeNotReached(
        targetBytes = targetBytes,
        smallestBytes = smallestBytes,
        fromPhotos = fromPhotos,
    )

    this is NotMadeSmallerException -> AppError.NotMadeSmaller(canTryMuchSmaller)

    else -> AppError.Unknown
}

/**
 * Android reports a full phone with the code ENOSPC in the error's message, for example
 * "write failed: ENOSPC (No space left on device)". It may be in the error that caused this one.
 */
private fun Throwable.isStorageFull(): Boolean =
    generateSequence(this) { it.cause }.any { it.message?.contains("ENOSPC") == true }
