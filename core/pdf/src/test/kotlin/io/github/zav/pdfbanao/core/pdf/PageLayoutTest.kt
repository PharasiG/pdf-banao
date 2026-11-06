package io.github.zav.pdfbanao.core.pdf

import io.github.zav.pdfbanao.core.image.SizeLimit
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageEncoding
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.model.Quality
import org.junit.Assert.assertEquals
import org.junit.Test

class PageLayoutTest {
    private val a4NoMargin = PdfOptions(pageSize = PageSize.A4, margin = Margin.None)

    @Test
    fun defaultOptionsAreA4SmallMarginMedium() {
        // PRD F4.
        assertEquals(
            PdfOptions(pageSize = PageSize.A4, margin = Margin.Small, quality = Quality.Medium),
            PdfOptions(),
        )
    }

    @Test
    fun a4WithoutMarginMatchesTheArchitecturePixelSizes() {
        // docs/ARCHITECTURE.md §6: High 2480 × 3508, Medium 1654 × 2339, Small 1240 × 1754.
        assertEquals(
            SizeLimit(longSide = 3508, shortSide = 2480),
            a4NoMargin.copy(quality = Quality.High).photoSizeLimit(),
        )
        assertEquals(
            SizeLimit(longSide = 2339, shortSide = 1654),
            a4NoMargin.copy(quality = Quality.Medium).photoSizeLimit(),
        )
        assertEquals(
            SizeLimit(longSide = 1754, shortSide = 1240),
            a4NoMargin.copy(quality = Quality.Small).photoSizeLimit(),
        )
    }

    @Test
    fun defaultLimitIsTheSpaceInsideTheSmallMarginAt200Dpi() {
        // (595.28 - 2 × 18) / 72 × 200 = 1553.6 and (841.89 - 2 × 18) / 72 × 200 = 2238.6
        assertEquals(SizeLimit(longSide = 2239, shortSide = 1554), PdfOptions().photoSizeLimit())
    }

    @Test
    fun aTriedEncodingSetsThePixelsInsteadOfTheQuality() {
        val limit = a4NoMargin.photoSizeLimit(PageEncoding(dotsPerInch = 100, jpegQuality = 35))

        assertEquals(SizeLimit(longSide = 1169, shortSide = 827), limit)
    }

    @Test
    fun sameAsPhotoPhotosAreAsBigAsOnA4() {
        assertEquals(
            a4NoMargin.photoSizeLimit(),
            a4NoMargin.copy(pageSize = PageSize.SameAsPhoto).photoSizeLimit(),
        )
    }

    @Test
    fun sameAsPhotoGivesThePageThePhotosShapeWithTheMargin() {
        // 400 × 200 pixels at 200 DPI is 2 × 1 inches: 144 × 72 points, with 18 points around.
        val options = PdfOptions(pageSize = PageSize.SameAsPhoto, margin = Margin.Small)

        val layout = layoutPage(400, 200, options, dotsPerInch = 200)

        assertEquals(PageLayout(180f, 108f, 18f, 18f, 144f, 72f), layout)
    }

    @Test
    fun sameAsPhotoWithoutMarginIsJustThePhoto() {
        val options = PdfOptions(pageSize = PageSize.SameAsPhoto, margin = Margin.None)

        val layout = layoutPage(300, 600, options, dotsPerInch = 150)

        assertEquals(PageLayout(144f, 288f, 0f, 0f, 144f, 288f), layout)
    }

    @Test
    fun portraitPhotoGetsAPortraitPage() {
        val layout = layoutPage(photoWidth = 1000, photoHeight = 2000, options = a4NoMargin)

        assertEquals(PageSize.A4.shortSidePoints, layout.pageWidth)
        assertEquals(PageSize.A4.longSidePoints, layout.pageHeight)
    }

    @Test
    fun landscapePhotoGetsALandscapePage() {
        val layout = layoutPage(photoWidth = 4000, photoHeight = 3000, options = a4NoMargin)

        assertEquals(PageSize.A4.longSidePoints, layout.pageWidth)
        assertEquals(PageSize.A4.shortSidePoints, layout.pageHeight)
    }

    @Test
    fun squarePhotoGetsAPortraitPage() {
        val layout = layoutPage(photoWidth = 500, photoHeight = 500, options = a4NoMargin)

        assertEquals(PageSize.A4.shortSidePoints, layout.pageWidth)
    }

    @Test
    fun tallPhotoFillsThePageHeightInsideTheMarginAndIsCentredSideways() {
        // Letter: 612 × 792 points. Inside an 18-point margin: 576 × 756.
        val options = PdfOptions(pageSize = PageSize.Letter, margin = Margin.Small)

        val layout = layoutPage(photoWidth = 100, photoHeight = 300, options = options)

        assertEquals(756f, layout.photoHeight, DELTA)
        assertEquals(252f, layout.photoWidth, DELTA)
        assertEquals(18f, layout.photoBottom, DELTA)
        assertEquals((612f - 252f) / 2, layout.photoLeft, DELTA)
    }

    @Test
    fun widePhotoFillsThePageWidthInsideTheMarginAndIsCentredUpAndDown() {
        // Landscape Letter: 792 × 612 points. Inside a 36-point margin: 720 × 540.
        val options = PdfOptions(pageSize = PageSize.Letter, margin = Margin.Big)

        val layout = layoutPage(photoWidth = 400, photoHeight = 100, options = options)

        assertEquals(720f, layout.photoWidth, DELTA)
        assertEquals(180f, layout.photoHeight, DELTA)
        assertEquals(36f, layout.photoLeft, DELTA)
        assertEquals((612f - 180f) / 2, layout.photoBottom, DELTA)
    }

    @Test
    fun smallPhotoIsMadeBiggerToFillThePage() {
        val layout = layoutPage(photoWidth = 30, photoHeight = 40, options = a4NoMargin)

        assertEquals(PageSize.A4.shortSidePoints, layout.photoWidth, DELTA)
    }

    @Test
    fun photoKeepsItsShape() {
        val layout = layoutPage(photoWidth = 1654, photoHeight = 1240, options = PdfOptions())

        assertEquals(1654f / 1240f, layout.photoWidth / layout.photoHeight, DELTA)
    }

    private companion object {
        const val DELTA = 0.01f
    }
}
