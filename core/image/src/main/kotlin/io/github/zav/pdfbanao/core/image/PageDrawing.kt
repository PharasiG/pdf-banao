package io.github.zav.pdfbanao.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.annotation.WorkerThread
import androidx.core.graphics.createBitmap
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource

/**
 * Draws [source] (a photo as stored, maybe read at a reduced size) as [plan] says: mirrored and
 * turned, cut, and scaled to exactly [PagePlan.outputSize], on a white background (a JPEG can't be
 * see-through; without this, the transparent parts of a PNG turn black). Then [filter] is applied.
 * Everything but the filter happens in one step, so only one extra bitmap is made.
 */
@WorkerThread
internal fun drawPage(
    source: Bitmap,
    plan: PagePlan,
    filter: PageFilter,
): Bitmap {
    val matrix = Matrix().apply {
        if (plan.mirrored) setScale(-1f, 1f)
        postRotate(plan.turn.toFloat())
        // Mirroring and turning move the picture off the top-left corner. Move it back.
        val turned = RectF(0f, 0f, source.width.toFloat(), source.height.toFloat())
        mapRect(turned)
        postTranslate(-turned.left, -turned.top)
        // Keep only the crop, scaled to the page picture's size.
        postTranslate(-plan.crop.left * turned.width(), -plan.crop.top * turned.height())
        postScale(
            plan.outputSize.width / (plan.crop.width * turned.width()),
            plan.outputSize.height / (plan.crop.height * turned.height()),
        )
    }
    val page = createBitmap(plan.outputSize.width, plan.outputSize.height, Bitmap.Config.ARGB_8888)
    page.eraseColor(Color.WHITE)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    if (filter != PageFilter.Original) {
        // Black & white starts from grey too.
        paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    }
    Canvas(page).drawBitmap(source, matrix, paint)
    page.setHasAlpha(false)
    if (filter == PageFilter.BlackAndWhite) page.makeBlackAndWhite()
    return page
}

/** Changes this bitmap to black and white, in place ([BlackAndWhite]). */
private fun Bitmap.makeBlackAndWhite() {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    BlackAndWhite.apply(pixels, width, height)
    setPixels(pixels, 0, width, 0, 0, width, height)
}

/**
 * A page's look for small pictures on screen, like the Arrange pages grid: [upright] (a photo
 * already the right way up, as Coil shows it) turned, cut and coloured as [page] says. The result
 * keeps the pictures' scale. [upright] is not changed or recycled.
 */
object PageLook {
    @WorkerThread
    fun applyTo(
        upright: Bitmap,
        page: PageSource,
    ): Bitmap {
        val plan = PagePlan.of(
            stored = PixelSize(upright.width, upright.height),
            orientation = ExifOrientation.NORMAL,
            page = page,
            limit = null,
        )
        return drawPage(upright, plan, page.filter)
    }
}
