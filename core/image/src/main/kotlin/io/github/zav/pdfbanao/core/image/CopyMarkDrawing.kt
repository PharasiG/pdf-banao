package io.github.zav.pdfbanao.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.WorkerThread
import androidx.core.graphics.createBitmap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * The words written across a copy ("Write on copies", decision 039), like "For SBI KYC only": in
 * bold, slanted up across the page like a line written on a photocopy, on a see-through
 * background. Drawn by Android, so Hindi and other scripts come out right (PdfBox can't join
 * Devanagari letters).
 */
object CopyMarkDrawing {
    /** Dark grey: readable on light and dark copies once it is made see-through on the page. */
    const val INK_COLOR: Int = 0xFF262626.toInt()

    /** How much it slants up, in degrees. */
    const val SLANT_DEGREES = 30f

    /**
     * Draws [text] (one or two lines; longer text wraps) slanted up by [SLANT_DEGREES], letters
     * [textSizePx] high. The picture is just big enough for the slanted words.
     *
     * The caller owns the bitmap and must `recycle()` it.
     */
    @WorkerThread
    fun draw(
        text: String,
        textSizePx: Float = TEXT_SIZE_PX,
    ): Bitmap {
        require(text.isNotBlank()) { "Nothing to write" }
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            color = INK_COLOR
            textSize = textSizePx
            typeface = Typeface.DEFAULT_BOLD
        }
        // Long text wraps at about 24 letters, so it stays a line or two across the page.
        val lineWidth = minOf(paint.measureText(text), textSizePx * WRAP_AT_LETTERS).toInt() + 1
        val layout = StaticLayout.Builder.obtain(
            text.trim(),
            0,
            text.trim().length,
            paint,
            lineWidth,
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        val radians = Math.toRadians(SLANT_DEGREES.toDouble())
        val (cos, sin) = abs(cos(radians)).toFloat() to abs(sin(radians)).toFloat()
        val width = layout.width * cos + layout.height * sin
        val height = layout.width * sin + layout.height * cos
        val bitmap =
            createBitmap(ceil(width).toInt(), ceil(height).toInt(), Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        canvas.translate(width / 2f, height / 2f)
        canvas.rotate(-SLANT_DEGREES)
        canvas.translate(-layout.width / 2f, -layout.height / 2f)
        layout.draw(canvas)
        return bitmap
    }

    /** Big enough to stay sharp when the words fill a page. */
    private const val TEXT_SIZE_PX = 120f
    private const val WRAP_AT_LETTERS = 12f
}
