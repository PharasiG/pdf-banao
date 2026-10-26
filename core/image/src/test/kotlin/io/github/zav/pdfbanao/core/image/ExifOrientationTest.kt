package io.github.zav.pdfbanao.core.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExifOrientationTest {
    @Test
    fun eachTagGivesItsOrientation() {
        val expected = mapOf(
            1 to ExifOrientation.NORMAL,
            2 to ExifOrientation.FLIP_HORIZONTAL,
            3 to ExifOrientation.ROTATE_180,
            4 to ExifOrientation.FLIP_VERTICAL,
            5 to ExifOrientation.TRANSPOSE,
            6 to ExifOrientation.ROTATE_90,
            7 to ExifOrientation.TRANSVERSE,
            8 to ExifOrientation.ROTATE_270,
        )
        expected.forEach { (tag, orientation) ->
            assertEquals("tag $tag", orientation, ExifOrientation.fromTag(tag))
        }
    }

    @Test
    fun missingOrUnknownTagMeansAlreadyUpright() {
        for (tag in listOf(0, -1, 9, 255)) {
            assertEquals("tag $tag", ExifOrientation.NORMAL, ExifOrientation.fromTag(tag))
        }
    }

    /**
     * Checks each orientation's "mirror, then turn" against the EXIF standard's own description:
     * where the stored photo's first row and first column end up when it is shown.
     */
    @Test
    fun mirrorThenTurnMatchesTheExifStandard() {
        // For a stored photo 3 wide and 2 high, where its top-left pixel (0, 0), the next pixel in
        // the first row (1, 0) and the next pixel in the first column (0, 1) are shown.
        val firstRowAndColumn = mapOf(
            // First row along the top, first column down the left side.
            1 to listOf(0 to 0, 1 to 0, 0 to 1),
            // First row along the top (going right to left), first column down the right side.
            2 to listOf(2 to 0, 1 to 0, 2 to 1),
            // First row along the bottom (right to left), first column up the right side.
            3 to listOf(2 to 1, 1 to 1, 2 to 0),
            // First row along the bottom, first column up the left side.
            4 to listOf(0 to 1, 1 to 1, 0 to 0),
            // First row down the left side, first column along the top.
            5 to listOf(0 to 0, 0 to 1, 1 to 0),
            // First row down the right side, first column along the top (right to left).
            6 to listOf(1 to 0, 1 to 1, 0 to 0),
            // First row up the right side, first column along the bottom (right to left).
            7 to listOf(1 to 2, 1 to 1, 0 to 2),
            // First row up the left side, first column along the bottom.
            8 to listOf(0 to 2, 0 to 1, 1 to 2),
        )
        firstRowAndColumn.forEach { (tag, expected) ->
            val orientation = ExifOrientation.fromTag(tag)
            val shown = listOf(0 to 0, 1 to 0, 0 to 1).map { (x, y) -> show(x, y, orientation) }
            assertEquals("tag $tag", expected, shown)
        }
    }

    @Test
    fun onlyQuarterTurnsSwapWidthAndHeight() {
        val swapping = ExifOrientation.entries.filter { it.swapsSides }.map { it.tag }
        assertEquals(listOf(5, 6, 7, 8), swapping.sorted())
        assertFalse(ExifOrientation.NORMAL.swapsSides)
        assertTrue(ExifOrientation.ROTATE_90.swapsSides)
    }

    /**
     * Where pixel ([x], [y]) of a stored photo 3 wide and 2 high is shown: mirrored left-to-right
     * if needed, then turned clockwise a quarter turn at a time.
     */
    private fun show(
        x: Int,
        y: Int,
        orientation: ExifOrientation,
    ): Pair<Int, Int> {
        var width = 3
        var height = 2
        var point = if (orientation.mirrored) (width - 1 - x) to y else x to y
        repeat(orientation.clockwiseDegrees / 90) {
            // A quarter turn clockwise: the left column becomes the top row.
            point = (height - 1 - point.second) to point.first
            width = height.also { height = width }
        }
        return point
    }
}
