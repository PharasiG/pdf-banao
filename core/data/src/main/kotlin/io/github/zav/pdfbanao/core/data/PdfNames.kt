package io.github.zav.pdfbanao.core.data

import java.text.BreakIterator
import java.time.LocalDateTime
import java.util.Locale

/**
 * The rules for PDF file names (PRD F5). Plain Kotlin, so they are tested on the computer.
 * See docs/decisions/007-name-and-save.md.
 */
object PdfNames {
    /** The end of every PDF's file name. */
    const val EXTENSION = ".pdf"

    /**
     * The name a new PDF gets if the user doesn't type one, like `PDF_Banao_16-Oct-2026_14-30`:
     * the date and time, with no spaces, so it works on every upload form.
     * The month is always in English letters, also when the app is in Hindi.
     */
    fun defaultName(at: LocalDateTime): String = dated(DEFAULT_START, at)

    /** Like [defaultName], for an ID card's PDF (PRD F8): `ID_card_16-Oct-2026_14-30`. */
    fun defaultIdCardName(at: LocalDateTime): String = dated(ID_CARD_START, at)

    /** Like [defaultName], for a photo made smaller (task 5b.6): `Photo_16-Oct-2026_14-30`. */
    fun defaultPhotoName(at: LocalDateTime): String = dated(PHOTO_START, at)

    private fun dated(
        start: String,
        at: LocalDateTime,
    ): String {
        val month = MONTHS[at.monthValue - 1]
        return String.format(
            Locale.ROOT,
            "%s_%02d-%s-%04d_%02d-%02d",
            start,
            at.dayOfMonth,
            month,
            at.year,
            at.hour,
            at.minute,
        )
    }

    /**
     * The name the user typed, made safe for a file name: the characters files can't have
     * (`/ \ : * ? " < > |` and invisible control characters) are removed, and so is a ".pdf" the
     * user typed at the end (the app adds it). Spaces and dots at the start and end are removed, so
     * the file is not hidden. A very long name is cut short.
     *
     * Can be empty, for example if the user typed only "???". The caller then uses
     * [defaultName].
     */
    fun clean(name: String): String {
        val allowed = name.filterNot { it in NOT_ALLOWED || it.isISOControl() }
        val withoutExtension = allowed.trim().removeSuffixIgnoringCase(EXTENSION)
        return withoutExtension.trimEnds().cutToBytes(MAX_NAME_BYTES).trimEnds()
    }

    /**
     * [name] (already [clean]ed), or `name (1)`, `name (2)` … if a file with that name is already in
     * the folder. [takenFileNames] are the files' full names, with ".pdf". Upper and lower case
     * count as the same, because the phone's storage treats them the same.
     *
     * @param extension the end of the files' names: ".pdf", or "" for folders ("PDF to photos").
     * @return the name to use, without ".pdf".
     */
    fun unique(
        name: String,
        takenFileNames: Collection<String>,
        extension: String = EXTENSION,
    ): String {
        val taken = takenFileNames.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
        fun isFree(candidate: String) = (candidate + extension).lowercase(Locale.ROOT) !in taken
        if (isFree(name)) return name
        return generateSequence(1) { it + 1 }
            .map { number -> "$name ($number)" }
            .first(::isFree)
    }

    private fun String.removeSuffixIgnoringCase(suffix: String): String =
        if (endsWith(suffix, ignoreCase = true)) dropLast(suffix.length) else this

    /** Spaces and dots at the ends. A name starting with a dot would be a hidden file. */
    private fun String.trimEnds(): String = trim { it.isWhitespace() || it == '.' }

    /**
     * Cuts the text so it takes at most [maxBytes] bytes as UTF-8, the way file names are stored.
     * It cuts between whole letters, so a Hindi letter never loses its vowel sign (like कि).
     */
    private fun String.cutToBytes(maxBytes: Int): String {
        if (toByteArray(Charsets.UTF_8).size <= maxBytes) return this
        val letters = BreakIterator.getCharacterInstance(Locale.ROOT).also { it.setText(this) }
        var end = 0
        var bytes = 0
        var next = letters.next()
        while (next != BreakIterator.DONE) {
            bytes += substring(end, next).toByteArray(Charsets.UTF_8).size
            if (bytes > maxBytes) break
            end = next
            next = letters.next()
        }
        return substring(0, end)
    }

    /** `/ \ : * ? " < > |`: not allowed in file names on phones, computers or SD cards. */
    private const val DEFAULT_START = "PDF_Banao"
    private const val ID_CARD_START = "ID_card"
    private const val PHOTO_START = "Photo"

    private const val NOT_ALLOWED = "/\\:*?\"<>|"

    /**
     * A file name can be at most 255 bytes. This leaves room for " (12).pdf" and for the hidden
     * prefix Android adds while the file is being written (".pending-1234567890-").
     * 200 bytes is 200 English letters, or about 66 Hindi characters (3 bytes each).
     */
    private const val MAX_NAME_BYTES = 200

    private val MONTHS = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )
}
