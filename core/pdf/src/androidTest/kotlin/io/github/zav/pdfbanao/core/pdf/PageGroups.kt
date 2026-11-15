package io.github.zav.pdfbanao.core.pdf

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font

/** The size the page gets from its group in [putFirstPageInAGroup]. */
val GROUP_PAGE_SIZE: PDRectangle = PDRectangle.A5

/** The turn the page gets from its group in [putFirstPageInAGroup]. */
const val GROUP_PAGE_TURN = 90

/**
 * Writes a line of text on the first page of [document] (a new one, whose pages are all in one
 * list), then puts that page in a group of pages of its own that gives it its size, turn and font,
 * as some PDFs do. The page itself then has none of them.
 */
fun putFirstPageInAGroup(document: PDDocument) {
    val page = document.getPage(0)
    val resources = PDResources().apply { put(COSName.getPDFName("F1"), PDType1Font.HELVETICA) }
    PDPageContentStream(document, page).use { text ->
        text.beginText()
        text.setFont(PDType1Font.HELVETICA, 12f)
        text.newLineAtOffset(50f, 50f)
        text.showText("Page one")
        text.endText()
    }
    val pageDictionary = page.cosObject
    val root = document.pages.cosObject
    val group = COSDictionary().apply {
        setItem(COSName.TYPE, COSName.PAGES)
        setItem(COSName.KIDS, COSArray().apply { add(pageDictionary) })
        setInt(COSName.COUNT, 1)
        setItem(COSName.PARENT, root)
        setItem(COSName.MEDIA_BOX, GROUP_PAGE_SIZE.cosArray)
        setInt(COSName.ROTATE, GROUP_PAGE_TURN)
        setItem(COSName.RESOURCES, resources.cosObject)
    }
    listOf(COSName.MEDIA_BOX, COSName.RESOURCES, COSName.ROTATE).forEach {
        pageDictionary.removeItem(it)
    }
    pageDictionary.setItem(COSName.PARENT, group)
    (root.getDictionaryObject(COSName.KIDS) as COSArray).set(0, group)
}
