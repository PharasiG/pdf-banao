package io.github.zav.pdfbanao.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.annotation.WorkerThread
import androidx.core.graphics.createBitmap
import io.github.zav.pdfbanao.core.model.SignatureStroke
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * A signature drawn with a finger, as a picture for a PDF page ("Sign a PDF", decision 038): dark
 * blue ink, like a ballpoint pen, on a see-through background, so the page shows around the ink.
 */
object SignatureDrawing {
    /** Dark blue, like a ballpoint pen: forms usually ask for blue or black ink. */
    const val INK_COLOR: Int = 0xFF0B2E8C.toInt()

    /**
     * Draws [strokes] (in pixels of the pad they were drawn on) with lines [inkWidth] pixels wide,
     * cut to the ink with a small margin, and made smaller if it is longer than [maxLongSide]
     * pixels. Null if there is no ink.
     *
     * The caller owns the bitmap and must `recycle()` it.
     */
    @WorkerThread
    fun draw(
        strokes: List<SignatureStroke>,
        inkWidth: Float,
        maxLongSide: Int = MAX_LONG_SIDE,
    ): Bitmap? {
        if (strokes.isEmpty()) return null
        val xs = strokes.flatMap { it.points.filterIndexed { index, _ -> index % 2 == 0 } }
        val ys = strokes.flatMap { it.points.filterIndexed { index, _ -> index % 2 == 1 } }
        val margin = inkWidth * 2
        val left = xs.min() - margin
        val top = ys.min() - margin
        val inkWidthPx = xs.max() + margin - left
        val inkHeightPx = ys.max() + margin - top
        val scale = min(1f, maxLongSide / max(inkWidthPx, inkHeightPx))
        val bitmap = createBitmap(
            ceil(inkWidthPx * scale).toInt().coerceAtLeast(1),
            ceil(inkHeightPx * scale).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        canvas.translate(-left, -top)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_COLOR
            style = Paint.Style.STROKE
            strokeWidth = inkWidth
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        strokes.forEach { stroke ->
            val points = stroke.points
            if (points.size == 2) {
                // A tap: a dot, like the dot of an "i".
                canvas.drawPoint(points[0], points[1], paint)
            } else {
                val path = Path().apply {
                    moveTo(points[0], points[1])
                    for (index in 2 until points.size step 2) {
                        lineTo(
                            points[index],
                            points[index + 1],
                        )
                    }
                }
                canvas.drawPath(path, paint)
            }
        }
        return bitmap
    }

    /** Sharp enough for a signature on any page, small enough to keep the PDF small. */
    private const val MAX_LONG_SIDE = 1200
}
