package io.github.zav.pdfbanao.core.data

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfNamesTest {
    // Default name (PRD F5: "PDF_Banao_16-Oct-2026_14-30")

    @Test
    fun defaultNameIsTheDateAndTime() {
        val name = PdfNames.defaultName(LocalDateTime.of(2026, 10, 16, 14, 30, 59))

        assertEquals("PDF_Banao_16-Oct-2026_14-30", name)
    }

    @Test
    fun defaultNameHasTwoDigitDaysHoursAndMinutes() {
        val name = PdfNames.defaultName(LocalDateTime.of(2026, 3, 5, 9, 7))

        assertEquals("PDF_Banao_05-Mar-2026_09-07", name)
    }

    @Test
    fun anIdCardsDefaultNameSaysIdCard() {
        val name = PdfNames.defaultIdCardName(LocalDateTime.of(2026, 10, 16, 14, 30))

        assertEquals("ID_card_16-Oct-2026_14-30", name)
    }

    @Test
    fun defaultNameUsesTheTwentyFourHourClock() {
        assertEquals(
            "PDF_Banao_31-Dec-2026_23-59",
            PdfNames.defaultName(LocalDateTime.of(2026, 12, 31, 23, 59)),
        )
        assertEquals(
            "PDF_Banao_01-Jan-2027_00-00",
            PdfNames.defaultName(LocalDateTime.of(2027, 1, 1, 0, 0)),
        )
    }

    @Test
    fun defaultNameHasEveryMonthInShortEnglish() {
        val months = (1..12).map { month ->
            PdfNames.defaultName(LocalDateTime.of(2026, month, 1, 12, 0)).split("-")[1]
        }

        assertEquals(
            listOf(
                "Jan", "Feb", "Mar", "Apr", "May", "Jun",
                "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
            ),
            months,
        )
    }

    @Test
    fun defaultNameHasNoSpacesAndNeedsNoCleaning() {
        val name = PdfNames.defaultName(LocalDateTime.of(2026, 10, 16, 14, 30))

        assertTrue(' ' !in name)
        assertEquals(name, PdfNames.clean(name))
    }

    // Cleaning what the user typed

    @Test
    fun keepsANormalName() {
        assertEquals("Ramesh bills October", PdfNames.clean("Ramesh bills October"))
    }

    @Test
    fun keepsHindiNames() {
        assertEquals("राशन कार्ड", PdfNames.clean("राशन कार्ड"))
    }

    @Test
    fun removesEachCharacterFilesCannotHave() {
        listOf("/", "\\", ":", "*", "?", "\"", "<", ">", "|").forEach { bad ->
            assertEquals("Bill${bad}2026 -> ", "Bill2026", PdfNames.clean("Bill${bad}2026"))
        }
    }

    @Test
    fun removesSlashesFromADate() {
        assertEquals("Marksheet 12102026", PdfNames.clean("Marksheet 12/10/2026"))
    }

    @Test
    fun removesInvisibleControlCharacters() {
        assertEquals("AadhaarFront", PdfNames.clean("Aadhaar\nFront\t\u0000\u007F"))
    }

    @Test
    fun keepsOtherPunctuation() {
        assertEquals("Bill_(Oct)-2026, #1 & more!", PdfNames.clean("Bill_(Oct)-2026, #1 & more!"))
    }

    @Test
    fun removesSpacesAtTheEnds() {
        assertEquals("Bill", PdfNames.clean("   Bill  "))
    }

    @Test
    fun removesDotsAtTheEndsSoTheFileIsNotHidden() {
        assertEquals("Bill", PdfNames.clean("..Bill.."))
        assertEquals("v1.2 notes", PdfNames.clean("v1.2 notes"))
    }

    @Test
    fun removesAPdfEndingTheUserTyped() {
        assertEquals("Bill", PdfNames.clean("Bill.pdf"))
        assertEquals("Bill", PdfNames.clean("Bill.PDF "))
    }

    @Test
    fun onlyBadCharactersGiveAnEmptyName() {
        assertEquals("", PdfNames.clean("???"))
        assertEquals("", PdfNames.clean("   "))
        assertEquals("", PdfNames.clean(".pdf"))
        assertEquals("", PdfNames.clean(""))
    }

    @Test
    fun cutsAVeryLongNameTo200Bytes() {
        val cleaned = PdfNames.clean("a".repeat(300))

        assertEquals("a".repeat(200), cleaned)
    }

    @Test
    fun cutsALongHindiNameBetweenWholeLetters() {
        // "कि" is two characters (क + ि), 6 bytes. 40 of them are 240 bytes.
        val cleaned = PdfNames.clean("कि".repeat(40))

        assertEquals("कि".repeat(33), cleaned)
        assertTrue(cleaned.toByteArray(Charsets.UTF_8).size <= 200)
    }

    @Test
    fun cuttingNeverLeavesASpaceAtTheEnd() {
        val cleaned = PdfNames.clean("a".repeat(199) + " bc")

        assertEquals("a".repeat(199), cleaned)
    }

    // Names already in the folder (PRD F5: add (1), (2))

    @Test
    fun keepsTheNameWhenItIsFree() {
        assertEquals("Bill", PdfNames.unique("Bill", listOf("Other.pdf")))
    }

    @Test
    fun addsOneWhenTheNameIsTaken() {
        assertEquals("Bill (1)", PdfNames.unique("Bill", listOf("Bill.pdf")))
    }

    @Test
    fun addsTheNextFreeNumber() {
        val taken = listOf("Bill.pdf", "Bill (1).pdf", "Bill (2).pdf")

        assertEquals("Bill (3)", PdfNames.unique("Bill", taken))
    }

    @Test
    fun usesAGapInTheNumbers() {
        val taken = listOf("Bill.pdf", "Bill (2).pdf")

        assertEquals("Bill (1)", PdfNames.unique("Bill", taken))
    }

    @Test
    fun upperAndLowerCaseCountAsTheSameName() {
        assertEquals("Bill (1)", PdfNames.unique("Bill", listOf("BILL.PDF")))
    }

    @Test
    fun otherKindsOfFilesDoNotCount() {
        assertEquals("Bill", PdfNames.unique("Bill", listOf("Bill.jpg", "Bill")))
    }

    @Test
    fun foldersWithoutAnEndingGetANumberToo() {
        // "PDF to photos": a folder of photos per PDF (decision 027).
        val taken = listOf("Bill", "bill (1)", "Bill.pdf")

        assertEquals("Bill (2)", PdfNames.unique("Bill", taken, extension = ""))
    }
}
