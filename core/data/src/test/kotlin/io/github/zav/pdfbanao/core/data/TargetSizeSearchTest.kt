package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.Quality
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetSizeSearchTest {
    @Test
    fun stepsStartAtTheChosenQualityAndGetSmaller() {
        val medium = encodingSteps(Quality.Medium)

        assertEquals(Quality.Medium.encoding, medium.first())
        assertEquals(7, medium.size)
        // Each step keeps no more pixels and no more JPEG detail than the one before.
        medium.zipWithNext().forEach { (before, after) ->
            assertTrue("$before → $after", after.dotsPerInch <= before.dotsPerInch)
            assertTrue("$before → $after", after.jpegQuality <= before.jpegQuality)
            assertTrue("$before → $after", after != before)
        }
    }

    @Test
    fun everyQualityHasTheSameSmallestStep() {
        val smallest = encodingSteps(Quality.High).last()

        assertEquals(smallest, encodingSteps(Quality.Medium).last())
        assertEquals(smallest, encodingSteps(Quality.Small).last())
        assertEquals(Quality.High.encoding, encodingSteps(Quality.High).first())
        assertEquals(Quality.Small.encoding, encodingSteps(Quality.Small).first())
    }

    /** Pretends each step makes a PDF of [sizes] bytes, and remembers which steps were tried. */
    private class Sizes(
        vararg val sizes: Long,
    ) {
        val tried = mutableListOf<Int>()

        suspend fun search(target: Long) = findBestFit(sizes.size, target) { step ->
            tried += step
            sizes[step]
        }
    }

    @Test
    fun aPdfThatFitsIsMadeOnce() = runTest {
        val sizes = Sizes(150, 100, 50)

        val result = sizes.search(target = 200)

        assertEquals(SizeSearchResult.Fits(step = 0, bytes = 150), result)
        assertEquals(listOf(0), sizes.tried)
    }

    @Test
    fun ifEvenTheSmallestIsTooBigItSaysHowSmallItCanGet() = runTest {
        val sizes = Sizes(900, 700, 500, 300)

        val result = sizes.search(target = 200)

        assertEquals(SizeSearchResult.TooBig(smallestBytes = 300), result)
        assertEquals(listOf(0, 3), sizes.tried)
    }

    @Test
    fun findsTheBestStepThatFits() = runTest {
        val sizes = Sizes(900, 800, 700, 600, 500, 400, 300)

        val result = sizes.search(target = 550)

        assertEquals(SizeSearchResult.Fits(step = 4, bytes = 500), result)
    }

    @Test
    fun aSizeExactlyAtTheLimitFits() = runTest {
        val result = Sizes(900, 800, 700, 600, 500, 400, 300).search(target = 600)

        assertEquals(SizeSearchResult.Fits(step = 3, bytes = 600), result)
    }

    @Test
    fun neverTakesMoreThanFiveTries() = runTest {
        // Every possible answer, with the most steps any quality has (High: 9).
        for (fitsFrom in 1..8) {
            val sizes = Sizes(*LongArray(9) { if (it >= fitsFrom) 100L else 1_000L })

            val result = sizes.search(target = 500)

            assertEquals(SizeSearchResult.Fits(step = fitsFrom, bytes = 100), result)
            assertTrue("fits from $fitsFrom: ${sizes.tried}", sizes.tried.size <= 5)
        }
    }

    @Test
    fun withOneStepItIsTriedOnce() = runTest {
        val sizes = Sizes(300)

        assertEquals(SizeSearchResult.TooBig(smallestBytes = 300), sizes.search(target = 200))
        assertEquals(listOf(0), sizes.tried)
    }
}
