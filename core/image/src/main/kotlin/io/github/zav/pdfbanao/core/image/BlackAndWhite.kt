package io.github.zav.pdfbanao.core.image

import kotlin.math.floor

/**
 * Makes a picture only black and white, like a photocopy (the Black & white filter, PRD F3).
 *
 * Each pixel is compared with the brightness of the paper around it, not with one fixed level.
 * A photo of paper is often lighter on one side and has shadows; with one fixed level, the dark
 * side would turn black. Here, a pixel becomes black only if it is clearly darker than its
 * surroundings, like ink. (This is "adaptive thresholding", as in Bradley and Roth's method.)
 *
 * Plain Kotlin on ARGB pixels, so it is tested on the computer.
 */
internal object BlackAndWhite {
    /** A pixel this much darker than its surroundings (15%) counts as ink. */
    private const val INK_DARKER_BY = 0.15f

    /** The picture is cut into about this many blocks across its short side to measure the paper. */
    private const val BLOCKS_ACROSS = 40

    /** Blocks are at least this many pixels, so a block is bigger than a letter. */
    private const val MIN_BLOCK = 8

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    /** Changes [pixels] (ARGB, row by row, [width] × [height]) to black and white, in place. */
    fun apply(
        pixels: IntArray,
        width: Int,
        height: Int,
    ) {
        require(pixels.size == width * height) { "${pixels.size} pixels are not $width × $height" }
        val block = maxOf(MIN_BLOCK, minOf(width, height) / BLOCKS_ACROSS)
        val means = BlockMeans(pixels, width, height, block)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val index = y * width + x
                val isInk = brightness(pixels[index]) < means.around(x, y) * (1 - INK_DARKER_BY)
                pixels[index] = if (isInk) BLACK else WHITE
            }
        }
    }

    /** 0 (black) to 255 (white), as the eye sees it: green counts most, blue least. */
    fun brightness(pixel: Int): Int {
        val red = (pixel shr 16) and 0xFF
        val green = (pixel shr 8) and 0xFF
        val blue = pixel and 0xFF
        return (red * RED_PART + green * GREEN_PART + blue * BLUE_PART) / ALL_PARTS
    }

    // How much each colour counts for brightness, in thousandths (the ITU-R BT.601 weights).
    private const val RED_PART = 299
    private const val GREEN_PART = 587
    private const val BLUE_PART = 114
    private const val ALL_PARTS = 1000

    /** The average brightness of each [block] × [block] square, and a smooth mix of them. */
    private class BlockMeans(
        pixels: IntArray,
        width: Int,
        height: Int,
        private val block: Int,
    ) {
        private val columns = (width + block - 1) / block
        private val rows = (height + block - 1) / block
        private val means = FloatArray(columns * rows)

        init {
            val sums = LongArray(columns * rows)
            val counts = IntArray(columns * rows)
            for (y in 0 until height) {
                val row = y / block
                for (x in 0 until width) {
                    val cell = row * columns + x / block
                    sums[cell] += brightness(pixels[y * width + x]).toLong()
                    counts[cell]++
                }
            }
            for (cell in means.indices) means[cell] = sums[cell].toFloat() / counts[cell]
        }

        /**
         * The paper's brightness around ([x], [y]): the four nearest block averages, mixed by
         * distance, so there are no visible steps at the block edges.
         */
        fun around(
            x: Int,
            y: Int,
        ): Float {
            val (column, nextColumn, alongX) = between(x, columns)
            val (row, nextRow, alongY) = between(y, rows)
            val top = mix(mean(column, row), mean(nextColumn, row), alongX)
            val bottom = mix(mean(column, nextRow), mean(nextColumn, nextRow), alongX)
            return mix(top, bottom, alongY)
        }

        private fun mean(
            column: Int,
            row: Int,
        ) = means[row * columns + column]

        /** The two blocks whose centres are on each side of [position], and how far along it is. */
        private fun between(
            position: Int,
            count: Int,
        ): Triple<Int, Int, Float> {
            val blocks = (position + 0.5f) / block - 0.5f
            val first = floor(blocks).toInt().coerceIn(0, count - 1)
            val second = (first + 1).coerceAtMost(count - 1)
            return Triple(first, second, (blocks - first).coerceIn(0f, 1f))
        }

        private fun mix(
            a: Float,
            b: Float,
            amount: Float,
        ) = a + (b - a) * amount
    }
}
