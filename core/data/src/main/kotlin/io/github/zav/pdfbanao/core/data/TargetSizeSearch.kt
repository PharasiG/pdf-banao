package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.PageEncoding
import io.github.zav.pdfbanao.core.model.Quality

/**
 * The settings to try to make a PDF fit a size limit (PRD F4, docs/ARCHITECTURE.md §6), from the
 * user's chosen [quality] down to the lowest that is still readable: first a lower JPEG quality,
 * then fewer pixels as well. Each step makes a smaller file than the one before.
 */
internal fun encodingSteps(quality: Quality): List<PageEncoding> =
    LADDER.dropWhile { it != quality.encoding }

/** From the best (High) to the smallest. [Quality]'s own settings are on it. */
private val LADDER = listOf(
    Quality.High.encoding,
    PageEncoding(dotsPerInch = 300, jpegQuality = 70),
    Quality.Medium.encoding,
    PageEncoding(dotsPerInch = 200, jpegQuality = 60),
    Quality.Small.encoding,
    PageEncoding(dotsPerInch = 150, jpegQuality = 45),
    PageEncoding(dotsPerInch = 120, jpegQuality = 40),
    PageEncoding(dotsPerInch = 100, jpegQuality = 35),
    // The smallest: still readable on a phone screen, but blurry when printed.
    PageEncoding(dotsPerInch = 72, jpegQuality = 30),
)

/** What [findBestFit] found. */
internal sealed interface SizeSearchResult {
    /** [step] is the best step whose PDF fits; it was [bytes] big. */
    data class Fits(
        val step: Int,
        val bytes: Long,
    ) : SizeSearchResult

    /** Even the last step is too big: it was [smallestBytes]. */
    data class TooBig(
        val smallestBytes: Long,
    ) : SizeSearchResult
}

/**
 * Finds the best of [stepCount] steps (0 is the best quality, each next one smaller) whose PDF is at
 * most [targetBytes], with as few tries as possible: [measure] makes the PDF for a step and gives
 * its size, which takes as long as making the PDF.
 *
 * 1. The first step: if it fits, nothing needs to be made smaller (one try).
 * 2. The last step: if even that is too big, the target can't be reached.
 * 3. Otherwise, halve the steps between the last too-big and the first fitting one, until they
 *    are next to each other ("binary search"). For 7 steps this is at most 5 tries.
 *
 * With [lastFirst], steps 1 and 2 swap: for a search that will most likely not fit at its first
 * step, so a target that can't be reached is known after one try.
 */
internal suspend fun findBestFit(
    stepCount: Int,
    targetBytes: Long,
    lastFirst: Boolean = false,
    measure: suspend (step: Int) -> Long,
): SizeSearchResult {
    require(stepCount > 0) { "There must be a step to try" }
    val last = stepCount - 1
    if (lastFirst) {
        val lastBytes = measure(last)
        return when {
            lastBytes > targetBytes -> SizeSearchResult.TooBig(smallestBytes = lastBytes)
            last == 0 -> SizeSearchResult.Fits(step = 0, bytes = lastBytes)
            else -> searchBelow(last, lastBytes, targetBytes, measure)
        }
    }
    val firstBytes = measure(0)
    return when {
        firstBytes <= targetBytes -> SizeSearchResult.Fits(step = 0, bytes = firstBytes)
        last == 0 -> SizeSearchResult.TooBig(smallestBytes = firstBytes)
        else -> searchUpTo(last, targetBytes, measure)
    }
}

/** Steps 2 and 3 of [findBestFit], once step 0 is known to be too big. */
private suspend fun searchUpTo(
    last: Int,
    targetBytes: Long,
    measure: suspend (step: Int) -> Long,
): SizeSearchResult {
    val lastBytes = measure(last)
    if (lastBytes > targetBytes) return SizeSearchResult.TooBig(smallestBytes = lastBytes)
    return halve(SizeSearchResult.Fits(step = last, bytes = lastBytes), targetBytes, measure)
}

/** Steps 1 and 3 of [findBestFit] with `lastFirst`, once the last step is known to fit. */
private suspend fun searchBelow(
    last: Int,
    lastBytes: Long,
    targetBytes: Long,
    measure: suspend (step: Int) -> Long,
): SizeSearchResult {
    val firstBytes = measure(0)
    if (firstBytes <= targetBytes) return SizeSearchResult.Fits(step = 0, bytes = firstBytes)
    return halve(SizeSearchResult.Fits(step = last, bytes = lastBytes), targetBytes, measure)
}

/** Step 3 of [findBestFit]: step 0 is too big and [fitting] fits; halve the steps between. */
private suspend fun halve(
    fitting: SizeSearchResult.Fits,
    targetBytes: Long,
    measure: suspend (step: Int) -> Long,
): SizeSearchResult.Fits {
    var tooBig = 0
    var fits = fitting
    while (fits.step - tooBig > 1) {
        val middle = (tooBig + fits.step) / 2
        val bytes = measure(middle)
        if (bytes <= targetBytes) fits = SizeSearchResult.Fits(middle, bytes) else tooBig = middle
    }
    return fits
}

/**
 * The PDF can't be made as small as the user asked (PRD F4, F11). [fromPhotos]: it was made from
 * photos, not made smaller from a PDF.
 */
internal class TargetSizeNotReachedException(
    val targetBytes: Long,
    val smallestBytes: Long,
    val fromPhotos: Boolean = true,
) : Exception("Could not reach $targetBytes bytes. Smallest possible: $smallestBytes bytes.")
