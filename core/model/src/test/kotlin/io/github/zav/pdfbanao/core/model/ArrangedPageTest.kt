package io.github.zav.pdfbanao.core.model

import kotlinx.serialization.descriptors.elementNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ArrangedPageTest {
    @Test
    fun allOfIsEveryPageInOrderUnturned() {
        assertEquals(
            listOf(ArrangedPage.FromPdf(0), ArrangedPage.FromPdf(1), ArrangedPage.FromPdf(2)),
            ArrangedPage.allOf(3),
        )
    }

    @Test
    fun aPdfPageTurnsAQuarterAtATimeAndComesRound() {
        val turns = generateSequence(ArrangedPage.FromPdf(4) as ArrangedPage) { it.turnedRight() }
            .take(5)
            .map { (it as ArrangedPage.FromPdf).turn }
            .toList()

        assertEquals(listOf(0, 90, 180, 270, 0), turns)
    }

    @Test
    fun aPhotoPageTurnsItsPhoto() {
        val photo = PageSource("content://photo/1", rotation = 270)

        val turned = ArrangedPage.FromPhoto(photo).turnedRight()

        assertEquals(ArrangedPage.FromPhoto(photo.copy(rotation = 0)), turned)
    }

    @Test
    fun onlyQuarterTurnsAndRealPagesAreAllowed() {
        assertThrows(IllegalArgumentException::class.java) { ArrangedPage.FromPdf(0, turn = 45) }
        assertThrows(IllegalArgumentException::class.java) { ArrangedPage.FromPdf(-1) }
    }

    @Test
    fun bothKindsOfPageAreSavedUnderFixedNames() {
        // The screen's saved pages are read back by these names, so they mustn't change.
        val kinds = ArrangedPage.serializer().descriptor.getElementDescriptor(1)

        assertEquals(setOf("pdf_page", "photo"), kinds.elementNames.toSet())
    }
}
