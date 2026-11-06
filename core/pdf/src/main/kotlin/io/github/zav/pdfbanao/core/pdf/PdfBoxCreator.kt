package io.github.zav.pdfbanao.core.pdf

import android.content.Context
import android.graphics.Bitmap
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.zav.pdfbanao.core.image.ImageProcessor
import io.github.zav.pdfbanao.core.image.SizeLimit
import io.github.zav.pdfbanao.core.model.IdCard
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageEncoding
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Makes PDFs with PdfBox-Android, with every photo stored as a JPEG
 * (docs/decisions/001-pdf-engine.md).
 *
 * Each page: read the photo only as big as needed and the right way up ([ImageProcessor]), save
 * it as a JPEG, put the JPEG on the page, and free the photo's memory before the next page.
 * Choices are explained in docs/decisions/006-making-the-pdf.md.
 */
class PdfBoxCreator internal constructor(
    context: Context,
    private val imageProcessor: ImageProcessor,
    /** True keeps unfinished pages in memory (PdfBox's default). Only for the memory test. */
    private val keepPagesInMemory: Boolean,
) : PdfCreator {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        imageProcessor: ImageProcessor,
    ) : this(context, imageProcessor, keepPagesInMemory = false)

    init {
        // PdfBox reads a few built-in files (like fonts) from the app. Calling this again is fine.
        PDFBoxResourceLoader.init(context)
    }

    override suspend fun createFromImages(
        pages: List<PageSource>,
        options: PdfOptions,
        output: OutputStream,
        workFolder: File,
        encoding: PageEncoding,
        onProgress: (JobProgress) -> Unit,
    ) {
        require(pages.isNotEmpty()) { "A PDF needs at least one page" }
        withContext(Dispatchers.IO) {
            newDocument(workFolder).use { document ->
                val limit = options.photoSizeLimit(encoding)
                pages.forEachIndexed { index, page ->
                    ensureActive()
                    onProgress(JobProgress(current = index + 1, total = pages.size))
                    addPhotoPage(document, page, limit, options, encoding)
                }
                ensureActive()
                document.save(output)
            }
        }
    }

    override suspend fun createIdCard(
        card: IdCard,
        output: OutputStream,
        workFolder: File,
        encoding: PageEncoding,
        onProgress: (JobProgress) -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            val sides = card.sides
            val layout = layoutIdCard(sides.map(imageProcessor::aspectRatio), card.makeBigger)
            newDocument(workFolder).use { document ->
                val pdfPage = PDPage(PDRectangle(layout.pageWidth, layout.pageHeight))
                document.addPage(pdfPage)
                PDPageContentStream(document, pdfPage).use { content ->
                    sides.zip(layout.sides).forEachIndexed { index, (side, place) ->
                        ensureActive()
                        onProgress(JobProgress(current = index + 1, total = sides.size))
                        val photo = imageProcessor.decode(side, place.sizeLimit(encoding))
                        val jpeg = try {
                            jpegOf(photo, encoding)
                        } finally {
                            photo.recycle()
                        }
                        // PDF pages count from the bottom-left corner.
                        content.drawImage(
                            JPEGFactory.createFromByteArray(document, jpeg),
                            place.left,
                            layout.pageHeight - place.top - place.height,
                            place.width,
                            place.height,
                        )
                    }
                }
                ensureActive()
                document.save(output)
            }
        }
    }

    private fun newDocument(workFolder: File): PDDocument {
        // By default PdfBox keeps every page's JPEG in memory until the PDF is saved: about
        // 0.5 MB a page, so 50 MB for 100 photos. A temporary file keeps memory use flat.
        val memory = if (keepPagesInMemory) {
            MemoryUsageSetting.setupMainMemoryOnly()
        } else {
            MemoryUsageSetting.setupTempFileOnly().setTempDir(workFolder)
        }
        return PDDocument(memory)
    }

    private fun addPhotoPage(
        document: PDDocument,
        page: PageSource,
        limit: SizeLimit,
        options: PdfOptions,
        encoding: PageEncoding,
    ) {
        val photo = imageProcessor.decode(page, limit)
        val layout: PageLayout
        val jpeg: ByteArray
        try {
            layout = layoutPage(photo.width, photo.height, options, encoding.dotsPerInch)
            jpeg = jpegOf(photo, encoding)
        } finally {
            photo.recycle()
        }

        // The JPEG goes into the PDF as it is, so the photo is not compressed a second time.
        val image = JPEGFactory.createFromByteArray(document, jpeg)
        val pdfPage = PDPage(PDRectangle(layout.pageWidth, layout.pageHeight))
        document.addPage(pdfPage)
        PDPageContentStream(document, pdfPage).use {
            it.drawImage(
                image,
                layout.photoLeft,
                layout.photoBottom,
                layout.photoWidth,
                layout.photoHeight,
            )
        }
    }

    private fun jpegOf(
        photo: Bitmap,
        encoding: PageEncoding,
    ): ByteArray = ByteArrayOutputStream(JPEG_BUFFER_BYTES).use {
        imageProcessor.encodeJpeg(photo, encoding.jpegQuality, it)
        it.toByteArray()
    }

    private companion object {
        /** A Medium page's JPEG is usually a few hundred KB. The buffer grows if needed. */
        const val JPEG_BUFFER_BYTES = 512 * 1024
    }
}
