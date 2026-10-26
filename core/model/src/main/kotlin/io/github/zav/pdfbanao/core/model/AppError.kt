package io.github.zav.pdfbanao.core.model

/**
 * The simple kinds of problems the app tells the user about (docs/ARCHITECTURE.md §7).
 *
 * Each one has a single message in strings.xml that says what to do next. The raw error is never
 * shown. Tasks add the others from ARCHITECTURE §7 (like `WrongPassword`) when they need them.
 */
sealed interface AppError {
    /** The phone has no space left to write the file. */
    data object StorageFull : AppError

    /** A file is gone, or the app may no longer open it (for example a photo that was deleted). */
    data object FileNotFound : AppError

    /** The file opened, but it is not a photo this phone can read, or it is damaged. */
    data object UnreadablePhoto : AppError

    /** The job needed more memory than this phone has. */
    data object TooLargeForPhone : AppError

    /** Anything else. */
    data object Unknown : AppError
}
