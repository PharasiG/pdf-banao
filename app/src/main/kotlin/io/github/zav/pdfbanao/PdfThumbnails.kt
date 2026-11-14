package io.github.zav.pdfbanao

import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.pxOrElse
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.pdf.PdfRendererService

/**
 * Lets the image loader (Coil) show a [PdfThumbnail]: a page of a PDF (usually its first), drawn by
 * [PdfRendererService] only as wide as it is shown (docs/ARCHITECTURE.md §6: about 300 pixels).
 * Coil keeps the pictures in memory, so scrolling back doesn't draw them again.
 */
internal class PdfThumbnailFetcher(
    private val thumbnail: PdfThumbnail,
    private val options: Options,
    private val renderer: PdfRendererService,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val widthPx = options.size.width.pxOrElse { DEFAULT_WIDTH_PX }.coerceIn(1, MAX_WIDTH_PX)
        val page = renderer.renderPage(
            thumbnail.pdfUri,
            index = thumbnail.pageIndex,
            widthPx = widthPx,
        )
        return ImageFetchResult(
            image = page.asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(
        private val renderer: PdfRendererService,
    ) : Fetcher.Factory<PdfThumbnail> {
        override fun create(
            data: PdfThumbnail,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher = PdfThumbnailFetcher(data, options, renderer)
    }

    private companion object {
        const val DEFAULT_WIDTH_PX = 300

        /** Never more than a phone screen's width: it is only ever a small picture. */
        const val MAX_WIDTH_PX = 1080
    }
}

/** The name Coil keeps a [PdfThumbnail] under in memory. A changed file gets a new name. */
internal class PdfThumbnailKeyer : Keyer<PdfThumbnail> {
    override fun key(
        data: PdfThumbnail,
        options: Options,
    ): String = "pdf-thumbnail:${data.pdfUri}:${data.sizeBytes}:${data.pageIndex}"
}
