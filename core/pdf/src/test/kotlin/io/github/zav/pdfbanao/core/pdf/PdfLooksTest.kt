package io.github.zav.pdfbanao.core.pdf

import org.junit.Assert.assertEquals
import org.junit.Test

/** The quick look at a file before Android 8.0 and 8.1's PdfRenderer opens it (decision 030). */
class PdfLooksTest {
    private fun look(file: String): PdfLook = look(file.toByteArray(Charsets.ISO_8859_1))

    private fun look(file: ByteArray): PdfLook =
        PdfLooks.look(file.size.toLong()) { offset, length ->
            file.copyOfRange(offset.toInt(), minOf(file.size, offset.toInt() + length))
        }

    /** A small PDF with a classic cross-reference table; [trailer] is its trailer dictionary. */
    private fun classicPdf(
        trailer: String = "<< /Size 4 /Root 1 0 R >>",
        objects: String = OBJECTS,
        before: String = "",
    ): String {
        val start = "$before%PDF-1.7\n%âãÏÓ\n$objects"
        val xref = start.length
        return "${start}xref\n0 4\n$XREF_ROWS" + "trailer\n$trailer\nstartxref\n$xref\n%%EOF\n"
    }

    @Test
    fun aPlainPdfIsNotLocked() {
        assertEquals(PdfLook.NotLocked, look(classicPdf()))
    }

    @Test
    fun aPdfWithEncryptInItsTrailerNeedsPdfBox() {
        val locked = classicPdf(trailer = "<< /Size 4 /Root 1 0 R /Encrypt 5 0 R /ID [<01><01>] >>")

        assertEquals(PdfLook.NeedsPdfBox, look(locked))
    }

    @Test
    fun aFileThatIsNotAPdfIsSaidSo() {
        assertEquals(PdfLook.NotPdf, look("Not a PDF at all, just some notes."))
        assertEquals(PdfLook.NotPdf, look("<html><body>404 Not Found</body></html>"))
        assertEquals(PdfLook.NotPdf, look(""))
        assertEquals(PdfLook.NotPdf, look("%PDF-"))
    }

    @Test
    fun theHeaderMayComeAfterAFewBytes() {
        // PDF readers look for "%PDF-" in the first 1024 bytes.
        assertEquals(PdfLook.NotLocked, look(classicPdf(before = "x".repeat(900))))
        assertEquals(PdfLook.NotPdf, look(classicPdf(before = "x".repeat(1100))))
    }

    @Test
    fun aLongTableHasItsTrailerAtTheEnd() {
        val rows = "0000000000 65535 f \n" + "0000000010 00000 n \n".repeat(1000)
        val start = "%PDF-1.4\n$OBJECTS"
        val plain = "${start}xref\n0 1001\n${rows}trailer\n<< /Size 1001 /Root 1 0 R >>\n" +
            "startxref\n${start.length}\n%%EOF\n"
        val locked = plain.replace("/Root 1 0 R", "/Root 1 0 R /Encrypt 9 0 R")

        assertEquals(PdfLook.NotLocked, look(plain))
        assertEquals(PdfLook.NeedsPdfBox, look(locked))
    }

    @Test
    fun aLinearizedPdfIsCheckedByItsFirstPageTrailer() {
        // The last startxref points to the first page's table near the start. Its trailer has
        // /Encrypt; the trailer at the end only has /Size. The PDF is padded so the start isn't in
        // the last 4 kB.
        val head = "%PDF-1.7\n1 0 obj << /Linearized 1 >> endobj\n"
        val firstXref = head.length
        val firstPage = "${head}xref\n1 3\n" + "0000000010 00000 n \n".repeat(3) +
            "trailer\n<< /Size 4 /Root 2 0 R /Encrypt 3 0 R /Prev 9000 >>\nstartxref\n0\n%%EOF\n"
        val padding = "% padding\n".repeat(600)
        val end = "xref\n0 1\n0000000000 65535 f \ntrailer\n<< /Size 4 >>\n" +
            "startxref\n$firstXref\n%%EOF\n"
        val notLocked = firstPage.replace(" /Encrypt 3 0 R", "")

        assertEquals(PdfLook.NeedsPdfBox, look(firstPage + padding + end))
        assertEquals(PdfLook.NotLocked, look(notLocked + padding + end))
    }

    @Test
    fun aCrossReferenceStreamIsReadToo() {
        val start = "%PDF-1.5\n$OBJECTS"
        fun pdf(dictionary: String) = "${start}12 0 obj\n$dictionary\nstream\n" +
            "\u0001\u0002".repeat(20) + "\nendstream\nendobj\nstartxref\n${start.length}\n%%EOF\n"
        val plain = "<< /Type /XRef /Size 13 /W [1 2 1] /Root 1 0 R >>"
        val locked = "<< /Type /XRef /Size 13 /W [1 2 1] /Root 1 0 R /Encrypt 11 0 R >>"

        assertEquals(PdfLook.NotLocked, look(pdf(plain)))
        assertEquals(PdfLook.NeedsPdfBox, look(pdf(locked)))
    }

    @Test
    fun anUnusualEndNeedsPdfBox() {
        val plain = classicPdf()
        // No startxref at all (cut off, or junk after the end).
        assertEquals(PdfLook.NeedsPdfBox, look(plain.substringBefore("startxref")))
        assertEquals(PdfLook.NeedsPdfBox, look(plain + "\u0000".repeat(5000)))
        // startxref points past the end, or at something that isn't a cross-reference section.
        fun pointingAt(offset: String) =
            plain.replace(Regex("startxref\n\\d+"), "startxref\n$offset")
        assertEquals(PdfLook.NeedsPdfBox, look(pointingAt("99999")))
        assertEquals(PdfLook.NeedsPdfBox, look(pointingAt("0")))
        assertEquals(PdfLook.NeedsPdfBox, look(pointingAt("abc")))
    }

    @Test
    fun anObjectThatIsNotACrossReferenceStreamNeedsPdfBox() {
        val start = "%PDF-1.5\n"
        val pdf = "${start}1 0 obj\n<< /Type /Catalog >>\nstream\nx\nendstream\nendobj\n" +
            "startxref\n${start.length}\n%%EOF\n"

        assertEquals(PdfLook.NeedsPdfBox, look(pdf))
    }

    private companion object {
        const val OBJECTS = "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n" +
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n" +
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] >>\nendobj\n"
        const val XREF_ROWS = "0000000000 65535 f \n0000000015 00000 n \n0000000064 00000 n \n" +
            "0000000121 00000 n \n"
    }
}
