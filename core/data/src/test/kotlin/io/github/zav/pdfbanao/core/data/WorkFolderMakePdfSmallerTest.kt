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
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkFolderMakePdfSmallerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val shrinker = FakeShrinker()
    private val saver = FakeSaver()
    private val clock = Clock.fixed(Instant.parse("2026-11-15T10:30:00Z"), ZoneOffset.UTC)

    private val makePdfSmaller: MakePdfSmaller
        get() = WorkFolderMakePdfSmaller(saver, shrinker, clock)

    private val bills = pdf(1, "Bills.pdf")

    private fun level(level: SmallerLevel) = SmallerChoice.Level(level)

    @Test
    fun aLevelSavesTheNormalWaysPdfNamedAfterThePdf() = runTest {
        shrinker.normal = { 4_000 }

        val smaller = makePdfSmaller.makeSmaller(bills, level(SmallerLevel.Medium)) {}

        assertEquals(listOf(Made.Normal(Quality.Small.encoding)), shrinker.made)
        assertEquals("Bills_small", saver.name)
        assertEquals(4_000L, saver.made?.file?.length())
        assertEquals(3, saver.made?.pageCount)
        assertEquals("Bills_small.pdf", smaller.document.name)
        assertEquals(10_000L, smaller.sizeBeforeBytes)
        assertFalse(smaller.textBecamePictures)
    }

    @Test
    fun eachLevelHasItsOwnSettings() = runTest {
        shrinker.normal = { 4_000 }
        val made = SmallerLevel.entries.map { level ->
            shrinker.made.clear()
            makePdfSmaller.makeSmaller(bills, level(level)) {}
            shrinker.made.single()
        }

        assertEquals(
            listOf(
                Made.Normal(PageEncoding(dotsPerInch = 200, jpegQuality = 75)),
                Made.Normal(PageEncoding(dotsPerInch = 150, jpegQuality = 60)),
                Made.Normal(PageEncoding(dotsPerInch = 100, jpegQuality = 40)),
            ),
            made,
        )
    }

    @Test
    fun aPdfWithTextThatIsntClearlySmallerSaysToTryMuchSmaller() = runTest {
        shrinker.hasText = true
        // Only 4% smaller.
        shrinker.normal = { 9_600 }

        val error = runCatching {
            makePdfSmaller.makeSmaller(bills, level(SmallerLevel.Less)) {}
        }.exceptionOrNull()

        assertTrue(error is NotMadeSmallerException)
        assertTrue((error as NotMadeSmallerException).canTryMuchSmaller)
        assertEquals(listOf(Made.Normal(Quality.Medium.encoding)), shrinker.made)
        assertNull(saver.made)
    }

    @Test
    fun fivePercentSmallerIsEnough() = runTest {
        shrinker.hasText = true
        shrinker.normal = { 9_500 }

        makePdfSmaller.makeSmaller(bills, level(SmallerLevel.Less)) {}

        assertEquals(9_500L, saver.made?.file?.length())
    }

    @Test
    fun muchSmallerDrawsThePagesWhenTheNormalWayIsntEnough() = runTest {
        shrinker.hasText = true
        shrinker.normal = { 9_900 }
        shrinker.strong = { 3_000 }
        val progress = mutableListOf<JobProgress>()

        val smaller = makePdfSmaller.makeSmaller(bills, level(SmallerLevel.Much)) { progress += it }

        val much = PageEncoding(dotsPerInch = 100, jpegQuality = 40)
        assertEquals(listOf(Made.Normal(much), Made.Strong(much)), shrinker.made)
        assertEquals(3_000L, saver.made?.file?.length())
        assertTrue(smaller.textBecamePictures)
        assertEquals(
            listOf(1, 2, 3).map { JobProgress(it, 3, attempt = 1) } +
                listOf(1, 2, 3).map { JobProgress(it, 3, attempt = 2) },
            progress,
        )
        // The normal way's try is gone at once.
        assertEquals(listOf(saver.made?.file), saver.workFolder?.listFiles()?.toList())
    }

    @Test
    fun aPdfWithoutTextIsDrawnAtAnyLevelAndNeedsNoNote() = runTest {
        shrinker.hasText = false
        shrinker.normal = { 10_000 }
        shrinker.strong = { 5_000 }

        val smaller = makePdfSmaller.makeSmaller(bills, level(SmallerLevel.Medium)) {}

        assertEquals(Made.Strong(Quality.Small.encoding), shrinker.made.last())
        assertEquals(5_000L, saver.made?.file?.length())
        assertFalse(smaller.textBecamePictures)
    }

    @Test
    fun whenNothingMakesItSmallerItSaysItIsAlreadySmall() = runTest {
        shrinker.normal = { 9_900 }
        shrinker.strong = { 12_000 }

        val error = runCatching {
            makePdfSmaller.makeSmaller(bills, level(SmallerLevel.Much)) {}
        }.exceptionOrNull()

        assertFalse((error as NotMadeSmallerException).canTryMuchSmaller)
        assertNull(saver.made)
    }

    @Test
    fun underASizeKeepsTheBestNormalTryThatFits() = runTest {
        val sizes = listOf(9_000L, 8_000, 7_000, 6_000, 5_000, 4_000, 3_000, 2_000, 1_000)
        shrinker.normal = { sizes[NORMAL_STEPS.indexOf(it)] }

        val smaller = makePdfSmaller.makeSmaller(bills, SmallerChoice.UnderSize(5_500)) {}

        assertEquals(5_000L, saver.made?.file?.length())
        assertFalse(smaller.textBecamePictures)
        assertTrue(shrinker.made.all { it is Made.Normal })
        assertTrue("at most 5 tries: ${shrinker.made}", shrinker.made.size <= 5)
        assertEquals(listOf(saver.made?.file), saver.workFolder?.listFiles()?.toList())
    }

    @Test
    fun underASizeDrawsThePagesWhenTheNormalWayCantReachIt() = runTest {
        shrinker.hasText = true
        shrinker.normal = { 6_000 }
        val strongSizes = listOf(5_000L, 4_000, 3_000, 2_000, 1_000)
        shrinker.strong = { strongSizes[STRONG_STEPS.indexOf(it)] }

        val smaller = makePdfSmaller.makeSmaller(bills, SmallerChoice.UnderSize(3_500)) {}

        assertEquals(3_000L, saver.made?.file?.length())
        assertTrue(smaller.textBecamePictures)
        val strong = shrinker.made.filterIsInstance<Made.Strong>()
        // The smallest first: if even that is too big, one try is enough to know.
        assertEquals(Made.Strong(STRONG_STEPS.last()), strong.first())
        assertEquals(listOf(saver.made?.file), saver.workFolder?.listFiles()?.toList())
    }

    @Test
    fun aSizeThatCantBeReachedSaysTheSmallestPossibleAndSavesNothing() = runTest {
        shrinker.normal = { if (it == NORMAL_STEPS.last()) 4_000 else 6_000 }
        shrinker.strong = { 3_000 }

        val error = runCatching {
            makePdfSmaller.makeSmaller(bills, SmallerChoice.UnderSize(2_000)) {}
        }.exceptionOrNull()

        error as TargetSizeNotReachedException
        assertEquals(2_000L, error.targetBytes)
        assertEquals(3_000L, error.smallestBytes)
        assertFalse(error.fromPhotos)
        // The normal way's first and smallest, then the strong way's smallest.
        assertEquals(3, shrinker.made.size)
        assertNull(saver.made)
    }

    @Test
    fun aPdfWithoutPicturesIsMadeTheNormalWayOnlyOnce() = runTest {
        shrinker.pictureCount = 0
        shrinker.normal = { 9_000 }
        shrinker.strong = { 1_000 }

        makePdfSmaller.makeSmaller(bills, SmallerChoice.UnderSize(5_000)) {}

        assertEquals(1, shrinker.made.count { it is Made.Normal })
        assertEquals(1_000L, saver.made?.file?.length())
    }

    @Test
    fun theTriesAreCountedInTheProgress() = runTest {
        shrinker.normal = { if (it == NORMAL_STEPS.first()) 9_000 else 1_000 }
        val attempts = mutableListOf<Int>()

        makePdfSmaller.makeSmaller(bills, SmallerChoice.UnderSize(5_000)) { attempts += it.attempt }

        assertEquals(listOf(1, 1, 1) + List(3) { 2 }, attempts.take(6))
        assertEquals(shrinker.made.size, attempts.last())
    }

    @Test
    fun aPdfWithoutAUsableNameGetsADatedName() = runTest {
        shrinker.normal = { 4_000 }

        makePdfSmaller.makeSmaller(pdf(2, "???.pdf"), level(SmallerLevel.Medium)) {}

        assertEquals(PdfNames.defaultName(LocalDateTime.now(clock)), saver.name)
    }

    private fun pdf(
        id: Long,
        name: String,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = name,
        sizeBytes = 10_000,
        pageCount = 3,
        createdAt = Instant.parse("2026-11-15T10:00:00Z"),
        isLocked = false,
    )

    private sealed interface Made {
        data class Normal(
            val encoding: PageEncoding,
        ) : Made

        data class Strong(
            val encoding: PageEncoding,
        ) : Made
    }

    /**
     * A 3-page PDF of 10,000 bytes. Each way writes as many bytes as [normal] and [strong] say for
     * the settings, and reports each page.
     */
    private class FakeShrinker : PdfShrinker {
        var normal: (PageEncoding) -> Long = { 10_000 }
        var strong: (PageEncoding) -> Long = { 10_000 }
        var pictureCount = 2
        var hasText = false
        val made = mutableListOf<Made>()

        override suspend fun shrinkPictures(
            uri: String,
            encoding: PageEncoding,
            output: OutputStream,
            workFolder: File,
            onProgress: (JobProgress) -> Unit,
        ): ShrinkReport {
            made += Made.Normal(encoding)
            write(normal(encoding), output, onProgress)
            return ShrinkReport(
                sourceBytes = 10_000,
                pageCount = PAGES,
                pictureCount = pictureCount,
                hasText = hasText,
            )
        }

        override suspend fun redrawPages(
            uri: String,
            encoding: PageEncoding,
            output: OutputStream,
            workFolder: File,
            onProgress: (JobProgress) -> Unit,
        ): Int {
            made += Made.Strong(encoding)
            write(strong(encoding), output, onProgress)
            return PAGES
        }

        private fun write(
            bytes: Long,
            output: OutputStream,
            onProgress: (JobProgress) -> Unit,
        ) {
            (1..PAGES).forEach { onProgress(JobProgress(it, PAGES)) }
            output.write(ByteArray(bytes.toInt()))
        }

        companion object {
            const val PAGES = 3
        }
    }

    /** Calls `make` with a real folder and remembers what it made. */
    private inner class FakeSaver : NewPdfSaver {
        var name: String? = null
        var made: MadePdf? = null
        var workFolder: File? = null

        override suspend fun makeAndSave(
            name: String,
            make: suspend (workFolder: File) -> MadePdf,
        ): PdfDocumentInfo {
            this.name = name
            val work = folder.newFolder()
            workFolder = work
            val result = make(work)
            made = result
            return pdf(9, "$name.pdf")
        }

        override suspend fun makeAndSaveSeveral(
            names: List<String>,
            make: suspend (workFolder: File) -> List<MadePdf>,
        ): List<PdfDocumentInfo> = error("Not used by these tests")
    }

    private companion object {
        val NORMAL_STEPS = encodingSteps(Quality.High)
        val STRONG_STEPS = encodingSteps(Quality.Small)
    }
}
