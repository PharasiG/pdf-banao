package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageEncoding
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.Quality
import io.github.zav.pdfbanao.core.model.SmallerChoice
import io.github.zav.pdfbanao.core.model.SmallerLevel
import io.github.zav.pdfbanao.core.pdf.PdfShrinker
import io.github.zav.pdfbanao.core.pdf.ShrinkReport
import java.io.File
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject

/** "Make PDF smaller" (PRD F11): a smaller copy of a PDF. */
interface MakePdfSmaller {
    /**
     * Makes a smaller copy of [document] as [choice] asks, named after it, like
     * "Bills_small.pdf", and saves it like every new PDF ([NewPdfSaver]). The PDF itself doesn't
     * change (PRD §3.6). Run it with [JobRunner] as a long job.
     *
     * First the normal way: the pictures in the PDF are saved again as smaller JPEGs, and text
     * stays text. Only if that isn't enough, the strong way: each page becomes one picture
     * (docs/decisions/025-make-pdf-smaller.md says when).
     *
     * [onProgress] counts the pages of each try; [JobProgress.attempt] says which try it is.
     *
     * If the PDF can't be made clearly smaller, nothing is saved and the job fails with
     * [io.github.zav.pdfbanao.core.model.AppError.NotMadeSmaller]; if it can't be made as small
     * as [SmallerChoice.UnderSize] asks, with
     * [io.github.zav.pdfbanao.core.model.AppError.TargetSizeNotReached].
     *
     * @return the new PDF, and what the user is told about it.
     */
    suspend fun makeSmaller(
        document: PdfDocumentInfo,
        choice: SmallerChoice,
        onProgress: (JobProgress) -> Unit,
    ): SmallerPdf
}

/**
 * A PDF [MakePdfSmaller] has made and saved.
 *
 * @property document the new PDF, as it is in My PDFs.
 * @property sizeBeforeBytes how big the PDF was before ("Before: 4.2 MB → After: 380 KB").
 * @property textBecamePictures true if the pages had text and were drawn as pictures (the strong
 *   way): the text may no longer be selectable (PRD F11's note).
 */
data class SmallerPdf(
    val document: PdfDocumentInfo,
    val sizeBeforeBytes: Long,
    val textBecamePictures: Boolean,
)

/** [MakePdfSmaller] with [PdfShrinker], saved by [NewPdfSaver]. */
internal class WorkFolderMakePdfSmaller @Inject constructor(
    private val saver: NewPdfSaver,
    private val shrinker: PdfShrinker,
    private val clock: Clock,
) : MakePdfSmaller {
    override suspend fun makeSmaller(
        document: PdfDocumentInfo,
        choice: SmallerChoice,
        onProgress: (JobProgress) -> Unit,
    ): SmallerPdf {
        var made: Made? = null
        val saved = saver.makeAndSave(smallName(document)) { folder ->
            val tries = Tries(shrinker, document.uri, folder, onProgress)
            val result = when (choice) {
                is SmallerChoice.Level -> tries.atLevel(choice.level)
                is SmallerChoice.UnderSize -> tries.underSize(choice.targetBytes)
            }
            made = result
            MadePdf(result.file, result.pageCount)
        }
        val result = checkNotNull(made)
        return SmallerPdf(saved, result.sourceBytes, result.textBecamePictures)
    }

    /** "Bills_small" after the PDF, or a dated name if its name has nothing usable. */
    private fun smallName(document: PdfDocumentInfo): String {
        val base = PdfNames.clean(document.name.withoutPdfEnding())
        return if (base.isEmpty()) {
            PdfNames.defaultName(LocalDateTime.now(clock))
        } else {
            PdfNames.clean(base + SMALL_ENDING)
        }
    }

    private companion object {
        /** Not translated: it is part of a file name (PRD F11: `name_small.pdf`). */
        const val SMALL_ENDING = "_small"
    }
}

/**
 * The tries of one "Make PDF smaller" job, each a whole new PDF in [folder]. Only the try that is
 * kept stays there; the others are deleted at once.
 */
private class Tries(
    private val shrinker: PdfShrinker,
    private val uri: String,
    private val folder: File,
    private val onProgress: (JobProgress) -> Unit,
) {
    private var attempt = 0

    /** What the first try (always the normal way) found about the PDF. */
    private var found: ShrinkReport? = null
    private val report: ShrinkReport get() = checkNotNull(found)

    /**
     * A level: the normal way at the level's settings. If that isn't clearly smaller, the strong
     * way, but turning text into pictures only for "Much smaller" (a PDF without text loses
     * nothing by it).
     */
    suspend fun atLevel(level: SmallerLevel): Made {
        val encoding = level.encoding
        val normal = normal(encoding)
        if (isClearlySmaller(normal)) return Made(normal, report, textBecamePictures = false)
        normal.delete()
        if (level != SmallerLevel.Much && report.hasText) {
            throw NotMadeSmallerException(canTryMuchSmaller = true)
        }
        val strong = strong(encoding)
        if (isClearlySmaller(strong)) return Made(strong, report, report.hasText)
        throw NotMadeSmallerException(canTryMuchSmaller = level != SmallerLevel.Much)
    }

    /**
     * A size limit: the best settings of the normal way that fit ([findBestFit]). If even the
     * smallest is too big, the same for the strong way, which the user needs to reach the size.
     */
    suspend fun underSize(targetBytes: Long): Made {
        val normal = searchNormal(targetBytes)
        if (normal is Search.Found) return Made(normal.file, report, textBecamePictures = false)
        val strong = search(STRONG_STEPS, targetBytes, lastFirst = true) { strong(it) to null }
        if (strong is Search.Found) return Made(strong.file, report, report.hasText)
        throw TargetSizeNotReachedException(
            targetBytes = targetBytes,
            smallestBytes = minOf(smallestOf(normal), smallestOf(strong)),
            fromPhotos = false,
        )
    }

    /**
     * The normal way's search. A PDF without pictures it can make smaller comes out the same at
     * every setting, so it is made only once.
     */
    private suspend fun searchNormal(targetBytes: Long): Search {
        var firstBytes: Long? = null
        return search(NORMAL_STEPS, targetBytes, lastFirst = false) { encoding ->
            val first = firstBytes
            if (first != null && report.pictureCount == 0) {
                null to first
            } else {
                val file = normal(encoding)
                if (first == null) firstBytes = file.length()
                file to null
            }
        }
    }

    /**
     * Finds the best of [steps] whose PDF fits [targetBytes]. [make] makes a try's PDF, or gives
     * the size it would have without making it again.
     */
    private suspend fun search(
        steps: List<PageEncoding>,
        targetBytes: Long,
        lastFirst: Boolean,
        make: suspend (PageEncoding) -> Pair<File?, Long?>,
    ): Search {
        var best: File? = null
        val result = findBestFit(steps.size, targetBytes, lastFirst) { step ->
            val (file, knownBytes) = make(steps[step])
            val bytes = knownBytes ?: checkNotNull(file).length()
            if (file != null && bytes <= targetBytes) {
                // Each fitting try is better than the one kept before (binary search).
                best?.delete()
                best = file
            } else {
                file?.delete()
            }
            bytes
        }
        return when (result) {
            is SizeSearchResult.Fits -> Search.Found(checkNotNull(best))
            is SizeSearchResult.TooBig -> Search.TooBig(result.smallestBytes)
        }
    }

    private suspend fun normal(encoding: PageEncoding): File = nextTry { file, onPage ->
        val made = file.outputStream().buffered().use {
            shrinker.shrinkPictures(uri, encoding, it, folder, onPage)
        }
        if (found == null) found = made
    }

    private suspend fun strong(encoding: PageEncoding): File = nextTry { file, onPage ->
        file.outputStream().buffered().use {
            shrinker.redrawPages(uri, encoding, it, folder, onPage)
        }
    }

    private suspend fun nextTry(
        make: suspend (file: File, onPage: (JobProgress) -> Unit) -> Unit,
    ): File {
        attempt++
        val tryNumber = attempt
        val file = File(folder, "try-$tryNumber.pdf")
        make(file) { onProgress(it.copy(attempt = tryNumber)) }
        return file
    }

    /** At least 5% smaller: a copy that saves less isn't worth having in My PDFs. */
    private fun isClearlySmaller(file: File): Boolean {
        val before = report.sourceBytes
        return file.length() <= before - before / CLEARLY_SMALLER_PART
    }

    private fun smallestOf(search: Search): Long = (search as Search.TooBig).smallestBytes

    private sealed interface Search {
        class Found(
            val file: File,
        ) : Search

        class TooBig(
            val smallestBytes: Long,
        ) : Search
    }

    private companion object {
        /** 1/20: 5%. */
        const val CLEARLY_SMALLER_PART = 20

        /** The normal way tries every step, from High down (decision 011's list). */
        val NORMAL_STEPS = encodingSteps(Quality.High)

        /**
         * The strong way starts lower: it is only tried when the normal way's smallest is too big,
         * so its first steps would be too big too.
         */
        val STRONG_STEPS = encodingSteps(Quality.Small)
    }
}

/** The try a job keeps: its [file], with what the first try found about the PDF. */
private class Made(
    val file: File,
    report: ShrinkReport,
    val textBecamePictures: Boolean,
) {
    val pageCount = report.pageCount
    val sourceBytes = report.sourceBytes
}

/**
 * Each level's settings: "Less smaller" keeps photos sharp enough to print (Medium's for new
 * PDFs), "Medium" is like "Small file", and "Much smaller" is only for reading on a phone.
 */
internal val SmallerLevel.encoding: PageEncoding
    get() = when (this) {
        SmallerLevel.Less -> Quality.Medium.encoding
        SmallerLevel.Medium -> Quality.Small.encoding
        SmallerLevel.Much -> PageEncoding(dotsPerInch = 100, jpegQuality = 40)
    }

/**
 * The PDF could not be made clearly smaller with the chosen level. [canTryMuchSmaller]: "Much
 * smaller" may still work.
 */
internal class NotMadeSmallerException(
    val canTryMuchSmaller: Boolean,
) : Exception("The PDF could not be made smaller")
