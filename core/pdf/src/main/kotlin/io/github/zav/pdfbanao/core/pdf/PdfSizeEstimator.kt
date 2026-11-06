package io.github.zav.pdfbanao.core.pdf

import io.github.zav.pdfbanao.core.image.ImageProcessor
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Guesses how big a PDF will be, for the options sheet (PRD F4: "estimated file size"). */
interface PdfSizeEstimator {
    /**
     * About how many bytes the PDF of [pages] with [options] will be, without a size limit.
     * Takes a moment (it makes a few pages), so call it again only when something changed.
     */
    suspend fun estimate(
        pages: List<PageSource>,
        options: PdfOptions,
    ): Long
}

/**
 * Makes a few of the pages' JPEGs exactly as the PDF would (the first, middle and last page), and
 * counts their bytes without keeping them. The PDF is then about the average page times the
 * number of pages. Photos of the same kind of paper give pages of about the same size, so this is
 * close enough for "about 2.4 MB" (decision 011).
 */
internal class SamplePagesEstimator @Inject constructor(
    private val imageProcessor: ImageProcessor,
) : PdfSizeEstimator {
    override suspend fun estimate(
        pages: List<PageSource>,
        options: PdfOptions,
    ): Long = withContext(Dispatchers.Default) {
        if (pages.isEmpty()) return@withContext 0L
        val sample = listOf(0, pages.size / 2, pages.size - 1).distinct().map(pages::get)
        val limit = options.photoSizeLimit()
        val sampleBytes = sample.sumOf { page ->
            ensureActive()
            val photo = imageProcessor.decode(page, limit)
            try {
                ByteCounter().also {
                    imageProcessor.encodeJpeg(photo, options.quality.jpegQuality, it)
                }.count
            } finally {
                photo.recycle()
            }
        }
        sampleBytes * pages.size / sample.size + PDF_BYTES + PAGE_BYTES * pages.size
    }

    /** Counts what is written to it, and keeps nothing. */
    private class ByteCounter : OutputStream() {
        var count = 0L
            private set

        override fun write(byte: Int) {
            count++
        }

        override fun write(
            bytes: ByteArray,
            offset: Int,
            length: Int,
        ) {
            count += length
        }
    }

    private companion object {
        /** A PDF's own parts (header, table of contents), about 1 KB. */
        const val PDF_BYTES = 1_000L

        /** Each page's own parts besides its photo, about half a KB. */
        const val PAGE_BYTES = 500L
    }
}
