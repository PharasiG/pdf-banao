package io.github.zav.pdfbanao.feature.create.arrange

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import coil3.size.Size
import coil3.transform.Transformation
import io.github.zav.pdfbanao.core.image.PageLook
import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource

/**
 * Shows a page's picture on screen the way it will be in the PDF: turned, cut and coloured as the
 * user chose. Coil does this after it has loaded the photo at the small size it is shown at, so it
 * costs little. The drawing itself is [PageLook] in `:core:image`, the same as for the PDF.
 */
internal class PageLookTransformation(
    private val page: PageSource,
) : Transformation() {
    override val cacheKey: String = "page-look-${page.rotation}-${page.crop}-${page.filter}"

    override suspend fun transform(
        input: Bitmap,
        size: Size,
    ): Bitmap = PageLook.applyTo(input, page)
}

/** The transformations for [page]'s picture: none for an untouched page, so Coil can reuse it. */
internal fun pageLookOf(page: PageSource): List<Transformation> {
    val isUntouched = page.rotation == 0 && page.crop == null && page.filter == PageFilter.Original
    return if (isUntouched) emptyList() else listOf(PageLookTransformation(page))
}

/**
 * The crop the user drew on a [size] picture, as a [CropRect], or null if it is (nearly) the
 * whole picture. The fractions are kept inside the picture, as a finger can end just outside it.
 */
internal fun cropOf(
    region: Rect,
    size: IntSize,
): CropRect? {
    if (size.width <= 0 || size.height <= 0) return null
    val left = (region.left / size.width).coerceIn(0f, 1f)
    val top = (region.top / size.height).coerceIn(0f, 1f)
    val right = (region.right / size.width).coerceIn(0f, 1f)
    val bottom = (region.bottom / size.height).coerceIn(0f, 1f)
    val isTiny = right - left < MIN_CROP || bottom - top < MIN_CROP
    return if (isTiny) null else CropRect(left, top, right, bottom).takeUnless { it.isWhole }
}

/** Where [crop] is on a [size] picture, or the whole picture for no crop. */
internal fun regionOf(
    crop: CropRect?,
    size: IntSize,
): Rect {
    val width = size.width.toFloat()
    val height = size.height.toFloat()
    if (crop == null) return Rect(0f, 0f, width, height)
    return Rect(crop.left * width, crop.top * height, crop.right * width, crop.bottom * height)
}

/** A crop smaller than this (1% of a side) is a slip of the finger, not a crop. */
private const val MIN_CROP = 0.01f
