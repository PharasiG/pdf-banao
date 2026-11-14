package io.github.zav.pdfbanao.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import io.github.zav.pdfbanao.core.image.ImageProcessor
import io.github.zav.pdfbanao.core.model.ArrangedPage
import io.github.zav.pdfbanao.core.model.ArrangedPage.FromPdf
import io.github.zav.pdfbanao.core.model.ArrangedPage.FromPhoto
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Arranging a real PDF (PRD F14). The source's pages have different sizes, so their widths show
 * which page is which: page 1 is A4, page 2 Letter, page 3 A5, page 4 A3.
 */
@RunWith(AndroidJUnit4::class)
class PdfArrangerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val arranger = PdfBoxArranger(context, PdfBoxCreator(context, ImageProcessor(context)))
    private val photos = TestPhotos()
    private val testFolder = File(context.cacheDir, "pdf-arranger-test")
    private val workFolder = File(testFolder, "work")
    private val source = File(testFolder, "source.pdf")
    private val sourceUri: String get() = Uri.fromFile(source).toString()
    private val output = File(testFolder, "arranged.pdf")
    private val progress = mutableListOf<JobProgress>()

    private val sizes = listOf(PDRectangle.A4, PDRectangle.LETTER, PDRectangle.A5, PDRectangle.A3)

    @Before
    fun setUp() {
        workFolder.mkdirs()
        PDFBoxResourceLoader.init(context)
        writeSource()
    }

    @After
    fun tearDown() {
        photos.deleteAll()
        testFolder.deleteRecursively()
    }

    /** The source PDF, with [change] made to it before it is saved. */
    private fun writeSource(change: (PDDocument) -> Unit = {}) {
        PDDocument().use { document ->
            sizes.forEach { document.addPage(PDPage(it)) }
            change(document)
            document.save(source)
        }
    }

    private fun arrange(
        vararg pages: ArrangedPage,
        photoOptions: PdfOptions = PdfOptions(pageSize = PageSize.A4),
    ) = runBlocking {
        output.outputStream().use {
            arranger.arrange(sourceUri, pages.toList(), photoOptions, it, workFolder) { p ->
                progress += p
            }
        }
    }

    private fun <T> arranged(read: (PDDocument) -> T): T = PDDocument.load(output).use(read)

    private fun widths(): List<Int> = arranged { document ->
        document.pages.map { it.mediaBox.width.toInt() }
    }

    private fun width(page: Int) = sizes[page].width.toInt()

    @Test
    fun thePagesAreInTheNewOrderAndTheOnesLeftOutAreGone() {
        arrange(FromPdf(3), FromPdf(0), FromPdf(2))

        assertEquals(listOf(width(3), width(0), width(2)), widths())
        assertEquals((1..3).map { JobProgress(it, 3) }, progress)
    }

    @Test
    fun aTurnIsAddedToThePagesOwnTurn() {
        writeSource { document ->
            document.getPage(1).rotation = 90
            document.getPage(2).rotation = 270
        }

        arrange(FromPdf(0, turn = 90), FromPdf(1, turn = 90), FromPdf(2, turn = 180), FromPdf(3))

        assertEquals(listOf(90, 180, 90, 0), arranged { it.pages.map(PDPage::getRotation) })
    }

    @Test
    fun photosBecomePagesWhereTheyAreInTheOrder() {
        val photo = photos.write("photo.jpg", solid(Color.RED))

        arrange(FromPdf(1), FromPhoto(PageSource(photo)), FromPdf(3))

        assertEquals(listOf(width(1), PDRectangle.A4.width.toInt(), width(3)), widths())
        // The photo's page is made first, then the PDF's pages are put in.
        assertEquals((1..3).map { JobProgress(it, 3) }, progress)
    }

    @Test
    fun aPageKeepsWhatItTookFromItsGroupOfPages() {
        // Page 1 is in a group of its own that gives it its size, turn and font.
        writeSource { document ->
            val page = document.getPage(0)
            val resources = PDResources().apply {
                put(COSName.getPDFName("F1"), PDType1Font.HELVETICA)
            }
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
                setItem(COSName.MEDIA_BOX, PDRectangle.A5.cosArray)
                setInt(COSName.ROTATE, 90)
                setItem(COSName.RESOURCES, resources.cosObject)
            }
            listOf(COSName.MEDIA_BOX, COSName.RESOURCES, COSName.ROTATE).forEach {
                pageDictionary.removeItem(it)
            }
            pageDictionary.setItem(COSName.PARENT, group)
            (root.getDictionaryObject(COSName.KIDS) as COSArray).set(0, group)
        }
        PDDocument.load(source).use { assertEquals(90, it.getPage(0).rotation) }

        arrange(FromPdf(1), FromPdf(0, turn = 90))

        arranged { document ->
            val page = document.getPage(1)
            assertEquals(PDRectangle.A5.width.toInt(), page.mediaBox.width.toInt())
            assertEquals(180, page.rotation)
            assertTrue(page.resources.fontNames.any())
        }
    }

    @Test
    fun bookmarksStillGoToTheirPage() {
        writeSource { document ->
            val outline = PDDocumentOutline()
            document.documentCatalog.documentOutline = outline
            outline.addLast(
                PDOutlineItem().apply {
                    title = "A5 page"
                    destination = PDPageFitDestination().apply { page = document.getPage(2) }
                },
            )
        }

        arrange(FromPdf(2), FromPdf(0))

        arranged { document ->
            val bookmark = document.documentCatalog.documentOutline.firstChild
            assertEquals(0, document.pages.indexOf(bookmark.findDestinationPage(document)))
        }
    }

    @Test
    fun thePdfItselfDoesNotChange() {
        val before = source.readBytes()

        arrange(FromPdf(3, turn = 90), FromPdf(1))

        assertEquals(before.toList(), source.readBytes().toList())
    }

    @Test
    fun noPagesAPageTwiceOrOneNotInThePdfIsAProblem() {
        assertThrows(IllegalArgumentException::class.java) { arrange() }
        assertThrows(IllegalArgumentException::class.java) { arrange(FromPdf(1), FromPdf(1)) }
        assertThrows(IllegalArgumentException::class.java) { arrange(FromPdf(0), FromPdf(4)) }
    }

    @Test
    fun aLockedPdfIsAProblem() {
        // PdfBox can't save over the file it is reading, so the locked copy is made beside it.
        val locked = File(testFolder, "locked.pdf")
        PDDocument.load(source).use { document ->
            val policy = StandardProtectionPolicy("owner", "test123", AccessPermission())
            policy.encryptionKeyLength = 256
            document.protect(policy)
            document.save(locked)
        }
        locked.copyTo(source, overwrite = true)

        assertThrows(PdfPasswordException::class.java) { arrange(FromPdf(0)) }
    }

    private fun solid(color: Int): Bitmap = createBitmap(300, 400).apply { eraseColor(color) }
}
