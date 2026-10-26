package io.github.zav.pdfbanao.core.ui.text

import androidx.annotation.StringRes
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.ui.R

/**
 * The simple message for this problem, from strings.xml. Each message says what to do next
 * (docs/ARCHITECTURE.md §7). Use it with `stringResource(error.messageRes)`.
 */
@get:StringRes
val AppError.messageRes: Int
    get() = when (this) {
        AppError.StorageFull -> R.string.error_storage_full
        AppError.FileNotFound -> R.string.error_file_not_found
        AppError.UnreadablePhoto -> R.string.error_unreadable_photo
        AppError.TooLargeForPhone -> R.string.error_too_large_for_phone
        AppError.Unknown -> R.string.error_unknown
    }
