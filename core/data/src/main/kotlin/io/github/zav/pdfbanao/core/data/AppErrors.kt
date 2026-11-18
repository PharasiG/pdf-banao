package io.github.zav.pdfbanao.core.data

import android.annotation.SuppressLint
import io.github.zav.pdfbanao.core.image.UnreadablePhotoException
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import io.github.zav.pdfbanao.core.pdf.PdfPasswordNotUsableException
import io.github.zav.pdfbanao.core.pdf.UnreadablePdfException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Turns an error from a job into the simple [AppError] the user is told about
 * (docs/ARCHITECTURE.md §7). Errors the app doesn't know become [AppError.Unknown].
 *
 * @param isStorageLow true if the phone is nearly full now ([isStorageLow]). A file error that
 *   doesn't say why (like "Android did not make the new file") then becomes
 *   [AppError.StorageFull]: on a nearly full phone that is the likely reason, and "Delete some
 *   files" helps more than "Please try again" (decision 031).
 */
internal fun Throwable.toAppError(isStorageLow: () -> Boolean = { false }): AppError = when {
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

    this is IOException && isStorageLow() -> AppError.StorageFull

    else -> AppError.Unknown
}

/**
 * Android reports a full phone with the code ENOSPC in the error's message, for example
 * "write failed: ENOSPC (No space left on device)", or sometimes with the words only. Android's
 * database (My PDFs, MediaStore) says "database or disk is full (code 13 SQLITE_FULL)". It may be
 * in the error that caused this one.
 */
private fun Throwable.isStorageFull(): Boolean = generateSequence(this) { it.cause }.any { error ->
    val message = error.message.orEmpty()
    STORAGE_FULL_WORDS.any { message.contains(it, ignoreCase = true) }
}

private val STORAGE_FULL_WORDS = listOf("ENOSPC", "No space left on device", "SQLITE_FULL")

/**
 * True when the phone is nearly full, the way Android itself warns "Storage space running out":
 * less than 5% of the storage is free, or less than 500 MB on a big phone.
 *
 * @param freeBytes the space the app may still use.
 * @param totalBytes the size of the storage.
 */
internal fun isStorageLow(
    freeBytes: Long,
    totalBytes: Long,
): Boolean {
    val lowBelow = minOf(totalBytes / LOW_STORAGE_PARTS, LOW_STORAGE_MAX_BYTES)
    return totalBytes > 0 && freeBytes < lowBelow
}

/**
 * [isStorageLow] for the storage that holds [folder].
 *
 * `usableSpace`, not `StorageManager.getAllocatableBytes` (lint's advice): this explains a write
 * that has already failed, and that write could only use the space that was free, not space Android
 * could make by clearing other apps' caches.
 */
@SuppressLint("UsableSpace")
internal fun isStorageLow(folder: File): Boolean =
    isStorageLow(freeBytes = folder.usableSpace, totalBytes = folder.totalSpace)

/** 1 part in 20: 5%. */
private const val LOW_STORAGE_PARTS = 20L
private const val LOW_STORAGE_MAX_BYTES = 500L * 1024 * 1024
