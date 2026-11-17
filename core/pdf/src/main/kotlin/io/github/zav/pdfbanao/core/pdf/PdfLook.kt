package io.github.zav.pdfbanao.core.pdf

/**
 * What a quick look at a file's first and last bytes says about it, before Android 8.0 and 8.1's
 * `PdfRenderer` may open it (decision 030).
 */
internal enum class PdfLook {
    /** No "%PDF-" near the start: not a PDF. */
    NotPdf,

    /** A PDF whose newest trailer has no `/Encrypt`: it is not locked. */
    NotLocked,

    /**
     * It has an `/Encrypt` entry (locked, or only protected against changes), or its end isn't laid
     * out the usual way. PdfBox has to open it to know.
     */
    NeedsPdfBox,
}

/**
 * Looks at a file the way PDF readers start: the "%PDF-" header near the start, then the last
 * `startxref`, then the cross-reference section it points to and its trailer. Only a few kB are
 * read, so it is quick even for a 100 MB PDF.
 *
 * Plain Kotlin on bytes, so it is tested on the computer (`PdfLooksTest`).
 */
internal object PdfLooks {
    /** PDF readers look for the header in the first 1024 bytes. */
    const val HEAD_BYTES = 1024

    /**
     * Enough for the trailer and `startxref` at the end, and for a cross-reference stream's
     * dictionary.
     */
    const val PART_BYTES = 4096

    /**
     * @param size the file's size in bytes.
     * @param readAt reads up to `length` bytes from `offset` (fewer only at the end of the file).
     */
    fun look(
        size: Long,
        readAt: (offset: Long, length: Int) -> ByteArray,
    ): PdfLook = if (hasHeader(size, readAt)) lookAtTheEnd(size, readAt) else PdfLook.NotPdf

    private fun hasHeader(
        size: Long,
        readAt: (offset: Long, length: Int) -> ByteArray,
    ): Boolean = size >= MIN_PDF_BYTES &&
        readAt(0, minOf(size, HEAD_BYTES.toLong()).toInt()).indexOf(HEADER) >= 0

    private fun lookAtTheEnd(
        size: Long,
        readAt: (offset: Long, length: Int) -> ByteArray,
    ): PdfLook {
        val tailStart = maxOf(0, size - PART_BYTES)
        val tail = readAt(tailStart, (size - tailStart).toInt())
        val sectionStart = startXref(tail)?.takeIf { it in 0 until size }
        val section = sectionStart?.let {
            readAt(it, minOf(size - it, PART_BYTES.toLong()).toInt())
        }
        val trailer = section?.let { newestTrailer(it, tail) }
        return when {
            // Anything about encryption near the end: let PdfBox decide.
            tail.indexOf(ENCRYPT) >= 0 -> PdfLook.NeedsPdfBox

            trailer == null -> PdfLook.NeedsPdfBox

            trailer.indexOf(ENCRYPT) >= 0 -> PdfLook.NeedsPdfBox

            else -> PdfLook.NotLocked
        }
    }

    /** The number after the last "startxref", or null if there is none. */
    private fun startXref(tail: ByteArray): Long? {
        val keyword = tail.lastIndexOf(START_XREF)
        if (keyword < 0) return null
        val digitsStart = skipSpaces(tail, keyword + START_XREF.size)
        val digitsEnd = skipDigits(tail, digitsStart)
        val digits = digitsEnd - digitsStart
        return if (digits in
            1..MAX_DIGITS
        ) {
            String(tail, digitsStart, digits, Charsets.US_ASCII).toLong()
        } else {
            null
        }
    }

    /**
     * The dictionary of the newest trailer: after the "trailer" keyword of a classic
     * cross-reference table, or before "stream" in a cross-reference stream. Null if the section
     * isn't one of these, or its trailer isn't in the bytes read.
     *
     * A linearized PDF's last `startxref` points to the first page's table near the start, whose
     * trailer has the PDF's `/Encrypt`; the trailer at the very end may only have `/Size`. So the
     * section's own trailer is checked, and the one in [tail] only for a table longer than
     * [section].
     */
    private fun newestTrailer(
        section: ByteArray,
        tail: ByteArray,
    ): ByteArray? {
        val start = skipSpaces(section, 0)
        return when {
            section.startsWith(XREF, start) ->
                // A long table: its trailer is the one just before the last "startxref".
                section.from(section.indexOf(TRAILER)) ?: tail.from(tail.lastIndexOf(TRAILER))

            isObjectStart(section, start) -> {
                val streamAt = section.indexOf(STREAM)
                section
                    .takeIf { streamAt > start }
                    ?.copyOfRange(start, streamAt)
                    ?.takeIf { it.indexOf(XREF_TYPE) >= 0 }
            }

            else -> null
        }
    }

    /** "12 0 obj" at [from]. */
    private fun isObjectStart(
        bytes: ByteArray,
        from: Int,
    ): Boolean {
        val number = skipDigits(bytes, from)
        val generationStart = skipSpaces(bytes, number)
        val generation = skipDigits(bytes, generationStart)
        val hasNumbers = number > from && generation > generationStart
        return hasNumbers && bytes.startsWith(OBJ, skipSpaces(bytes, generation))
    }

    private fun skipDigits(
        bytes: ByteArray,
        from: Int,
    ): Int {
        var at = from
        while (at < bytes.size && bytes[at] >= ZERO && bytes[at] <= NINE) at++
        return at
    }

    private fun skipSpaces(
        bytes: ByteArray,
        from: Int,
    ): Int {
        var at = from
        while (at < bytes.size && bytes[at] in SPACES) at++
        return at
    }

    private const val MIN_PDF_BYTES = 8L
    private const val MAX_DIGITS = 18
    private val HEADER = "%PDF-".toByteArray(Charsets.US_ASCII)
    private val ENCRYPT = "/Encrypt".toByteArray(Charsets.US_ASCII)
    private val START_XREF = "startxref".toByteArray(Charsets.US_ASCII)
    private val XREF = "xref".toByteArray(Charsets.US_ASCII)
    private val TRAILER = "trailer".toByteArray(Charsets.US_ASCII)
    private val STREAM = "stream".toByteArray(Charsets.US_ASCII)
    private val OBJ = "obj".toByteArray(Charsets.US_ASCII)
    private val XREF_TYPE = "/XRef".toByteArray(Charsets.US_ASCII)
    private const val ZERO: Byte = 0x30 // '0'
    private const val NINE: Byte = 0x39 // '9'

    // PDF white space: NUL, tab, line feed, form feed, carriage return, space.
    private val SPACES = byteArrayOf(0, 9, 10, 12, 13, 32)
}

private fun ByteArray.startsWith(
    word: ByteArray,
    at: Int,
): Boolean = at >= 0 && at + word.size <= size && word.indices.all { this[at + it] == word[it] }

/** Where [word] first starts, or -1. */
private fun ByteArray.indexOf(word: ByteArray): Int =
    (0..size - word.size).firstOrNull { startsWith(word, it) } ?: -1

/** Where [word] last starts, or -1. */
private fun ByteArray.lastIndexOf(word: ByteArray): Int =
    (size - word.size downTo 0).firstOrNull { startsWith(word, it) } ?: -1

/** The bytes from [index] to the end, or null if [index] is -1 (not found). */
private fun ByteArray.from(index: Int): ByteArray? =
    if (index >= 0) copyOfRange(index, size) else null
