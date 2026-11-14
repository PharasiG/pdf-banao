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

    /**
     * Even at the lowest quality, the PDF is bigger than the size the user asked for (PRD F4):
     * "Could not reach 200 KB. Smallest possible: 260 KB."
     */
    data class TargetSizeNotReached(
        val targetBytes: Long,
        val smallestBytes: Long,
    ) : AppError

    /** The PDF is locked with a password, and none was given (PRD F10: ask for it). */
    data object PdfLocked : AppError

    /** The password typed for a locked PDF is not its password. */
    data object WrongPassword : AppError

    /** The file is not a PDF this phone can read, or it is damaged. */
    data object NotAPdf : AppError

    /** Anything else. */
    data object Unknown : AppError
}
