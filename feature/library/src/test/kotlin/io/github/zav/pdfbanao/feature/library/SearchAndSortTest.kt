package io.github.zav.pdfbanao.feature.library

import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchAndSortTest {
    private fun pdf(
        id: Long,
        name: String,
        sizeBytes: Long = 1_000,
        createdAt: String = "2026-11-14T10:00:00Z",
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://pdf/$id",
        name = name,
        sizeBytes = sizeBytes,
        pageCount = 1,
        createdAt = Instant.parse(createdAt),
        isLocked = false,
    )

    @Test
    fun aHindiNameIsFoundToo() {
        val hindi = pdf(1, "बिजली बिल.pdf")

        assertEquals(
            listOf(hindi),
            searchAndSort(listOf(hindi, pdf(2, "Other.pdf")), "बिजली", PdfSort.Newest),
        )
    }

    @Test
    fun anEmptySearchKeepsEverything() {
        val all = listOf(pdf(1, "A.pdf"), pdf(2, "B.pdf"))

        assertEquals(2, searchAndSort(all, "   ", PdfSort.Newest).size)
    }

    @Test
    fun equalNamesOrSizesPutTheNewestFirst() {
        val older = pdf(1, "Bills.pdf", createdAt = "2026-11-01T10:00:00Z")
        val newer = pdf(2, "Bills.pdf", createdAt = "2026-11-02T10:00:00Z")

        assertEquals(listOf(newer, older), searchAndSort(listOf(older, newer), "", PdfSort.Name))
        assertEquals(listOf(newer, older), searchAndSort(listOf(older, newer), "", PdfSort.Biggest))
    }

    @Test
    fun theSameTimePutsTheLastAddedFirst() {
        val first = pdf(1, "One.pdf")
        val second = pdf(2, "Two.pdf")

        assertEquals(
            listOf(second, first),
            searchAndSort(listOf(first, second), "", PdfSort.Newest),
        )
    }
}
