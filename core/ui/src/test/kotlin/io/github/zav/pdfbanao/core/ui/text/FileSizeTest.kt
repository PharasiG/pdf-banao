package io.github.zav.pdfbanao.core.ui.text

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FileSizeTest {
    private fun english(bytes: Long) = fileSizeText(bytes, Locale.US)

    @Test
    fun sizesLookLikeAndroidsShortFileSize() {
        assertEquals("245 kB", english(245_000))
        assertEquals("87 kB", english(87_400))
        assertEquals("2.4 MB", english(2_400_000))
        assertEquals("1.0 MB", english(1_000_000))
        // From 10 on, whole numbers, half rounding up.
        assertEquals("20 MB", english(19_512_050))
        assertEquals("0.95 kB", english(950))
        assertEquals("900 B", english(900))
        assertEquals("1.5 GB", english(1_500_000_000))
    }

    @Test
    fun halfwayRoundsUp() {
        assertEquals("1.3 MB", english(1_250_000))
        assertEquals("150 kB", english(149_500))
    }

    @Test
    fun theUnitsStayInEnglishInHindi() {
        // PRD §7: "Keep PDF, WhatsApp, KB, MB in English in all languages".
        val hindi = Locale.forLanguageTag("hi-IN")

        assertEquals("141 kB", fileSizeText(141_000, hindi))
        assertEquals("1.8 MB", fileSizeText(1_800_000, hindi))
    }

    @Test
    fun theNumberIsWrittenTheLanguagesWay() {
        assertEquals("2,4 MB", fileSizeText(2_400_000, Locale.GERMANY))
    }

    @Test
    fun aSizeUnderALimitIsRoundedDownWithOneDecimal() {
        // Make photo smaller (decision 037): 49,789 bytes is under 50 kB, and says so.
        assertEquals("49.7 kB", limitSizeText(49_789, Locale.US))
        assertEquals("9.9 kB", limitSizeText(9_999, Locale.US))
        assertEquals("0.5 kB", limitSizeText(500, Locale.US))
        assertEquals("199.9 kB", limitSizeText(199_999, Locale.US))
        assertEquals(fileSizeText(1_250_000, Locale.US), limitSizeText(1_250_000, Locale.US))
    }
}
