package io.github.zav.pdfbanao.core.ui.text

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.ui.R

/**
 * The simple message for this problem, from strings.xml, with its numbers filled in. Each message
 * says what to do next (docs/ARCHITECTURE.md §7).
 */
@Composable
@ReadOnlyComposable
fun AppError.message(): String = when (this) {
    is AppError.TargetSizeNotReached -> stringResource(
        messageRes,
        formatFileSize(targetBytes),
        formatFileSize(smallestBytes),
    )

    else -> stringResource(messageRes)
}

/** The message's text in strings.xml. Use [message], which also fills in the numbers. */
@get:StringRes
val AppError.messageRes: Int
    get() = when (this) {
        AppError.StorageFull -> R.string.error_storage_full

        AppError.FileNotFound -> R.string.error_file_not_found

        AppError.UnreadablePhoto -> R.string.error_unreadable_photo

        AppError.TooLargeForPhone -> R.string.error_too_large_for_phone

        is AppError.TargetSizeNotReached -> if (fromPhotos) {
            R.string.error_target_size_not_reached
        } else {
            R.string.error_smaller_size_not_reached
        }

        is AppError.NotMadeSmaller -> if (canTryMuchSmaller) {
            R.string.error_not_made_smaller_try_much
        } else {
            R.string.error_not_made_smaller
        }

        AppError.PdfLocked -> R.string.error_pdf_locked

        AppError.WrongPassword -> R.string.error_wrong_password

        AppError.PasswordNotUsable -> R.string.error_password_not_usable

        AppError.NotAPdf -> R.string.error_not_a_pdf

        AppError.Unknown -> R.string.error_unknown
    }
