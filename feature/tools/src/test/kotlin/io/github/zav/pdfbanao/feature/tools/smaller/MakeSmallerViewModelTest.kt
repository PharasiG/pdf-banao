package io.github.zav.pdfbanao.feature.tools.smaller

import androidx.lifecycle.SavedStateHandle
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.MakePdfSmaller
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.SmallerPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.SmallerChoice
import io.github.zav.pdfbanao.core.model.SmallerLevel
import io.github.zav.pdfbanao.feature.tools.MainDispatcherRule
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MakeSmallerViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private val makePdfSmaller = FakeMakePdfSmaller()

    /** 4.2 MB, like PRD F11's example. */
    private val bills = pdf(1, sizeBytes = 4_200_000)

    /** A ViewModel for [document], whose state is being watched, as the screen does. */
    private fun TestScope.viewModel(document: PdfDocumentInfo = bills): MakeSmallerViewModel {
        repository.documents.value = listOf(document)
        val viewModel = MakeSmallerViewModel(
            documentId = document.id,
            savedStateHandle = SavedStateHandle(),
            documents = repository,
            makePdfSmaller = makePdfSmaller,
            jobRunner = JobRunner(backgroundScope),
            storagePermission = object : StoragePermission {
                override fun missingPermission(): String? = null
            },
        )
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        return viewModel
    }

    private fun MakeSmallerViewModel.choose(option: SmallerOption) =
        onEvent(MakeSmallerEvent.OptionChange(option))

    @Test
    fun startsWithMediumReadyToGo() = runTest {
        val state = viewModel().state.value

        assertEquals(bills, state.document)
        assertEquals(SmallerOption.Medium, state.option)
        assertEquals(SmallerChoice.Level(SmallerLevel.Medium), state.choice)
        assertTrue(state.canStart)
    }

    @Test
    fun eachChoiceMakesItsOwnSmallerChoice() = runTest {
        val viewModel = viewModel()
        val expected = mapOf(
            SmallerOption.Less to SmallerChoice.Level(SmallerLevel.Less),
            SmallerOption.Much to SmallerChoice.Level(SmallerLevel.Much),
            SmallerOption.Under100Kb to SmallerChoice.UnderSize(100_000),
            SmallerOption.Under200Kb to SmallerChoice.UnderSize(200_000),
            SmallerOption.Under500Kb to SmallerChoice.UnderSize(500_000),
            SmallerOption.Under1Mb to SmallerChoice.UnderSize(1_000_000),
        )

        expected.forEach { (option, choice) ->
            viewModel.choose(option)
            runCurrent()
            assertEquals(choice, viewModel.state.value.choice)
        }
    }

    @Test
    fun startMakesItSmallerWithTheChoiceAndOpensDone() = runTest {
        val viewModel = viewModel()
        viewModel.choose(SmallerOption.Under200Kb)
        runCurrent()

        viewModel.onEvent(MakeSmallerEvent.StartClick)
        runCurrent()

        assertEquals(bills to SmallerChoice.UnderSize(200_000), makePdfSmaller.asked)
        assertEquals(listOf(makePdfSmaller.made.document), viewModel.job.value.savedPdfs)
        assertEquals(makePdfSmaller.made, viewModel.madeSmaller(makePdfSmaller.made.document.id))
        assertNull(viewModel.madeSmaller(99))
    }

    @Test
    fun aSizeThePdfIsAlreadyUnderSaysSoAndCantStart() = runTest {
        val viewModel = viewModel(pdf(2, sizeBytes = 150_000))

        viewModel.choose(SmallerOption.Under200Kb)
        runCurrent()

        assertTrue(viewModel.state.value.isAlreadyUnder)
        assertFalse(viewModel.state.value.canStart)
        viewModel.onEvent(MakeSmallerEvent.StartClick)
        runCurrent()
        assertNull(makePdfSmaller.asked)
        viewModel.choose(SmallerOption.Under100Kb)
        runCurrent()
        assertFalse(viewModel.state.value.isAlreadyUnder)
        assertTrue(viewModel.state.value.canStart)
    }

    @Test
    fun otherSizeWaitsForASize() = runTest {
        val viewModel = viewModel()

        viewModel.choose(SmallerOption.OtherSize)
        runCurrent()

        assertTrue(viewModel.state.value.needsSize)
        assertFalse(viewModel.state.value.canStart)
        assertNull(viewModel.state.value.choice)
    }

    @Test
    fun otherSizeIsInKbOrMb() = runTest {
        val viewModel = viewModel()
        viewModel.choose(SmallerOption.OtherSize)

        viewModel.onEvent(MakeSmallerEvent.OtherSizeChange("300"))
        runCurrent()
        assertEquals(SmallerChoice.UnderSize(300_000), viewModel.state.value.choice)
        assertTrue(viewModel.state.value.canStart)

        viewModel.onEvent(MakeSmallerEvent.OtherUnitChange(SizeUnit.Mb))
        viewModel.onEvent(MakeSmallerEvent.OtherSizeChange("1,5"))
        runCurrent()
        assertEquals(SmallerChoice.UnderSize(1_500_000), viewModel.state.value.choice)
    }

    @Test
    fun theSizeBoxTakesOnlyANumber() = runTest {
        val viewModel = viewModel()
        viewModel.choose(SmallerOption.OtherSize)

        listOf("2", "25", "25a", "2.5.", "2.5", "1234567").forEach {
            viewModel.onEvent(MakeSmallerEvent.OtherSizeChange(it))
        }
        runCurrent()

        assertEquals("2.5", viewModel.state.value.otherSize)
        assertEquals("300", sizeTyped("३००", before = ""))
    }

    @Test
    fun aSizeOfNothingIsNoSize() = runTest {
        val viewModel = viewModel()
        viewModel.choose(SmallerOption.OtherSize)

        viewModel.onEvent(MakeSmallerEvent.OtherSizeChange("0"))
        runCurrent()

        assertTrue(viewModel.state.value.needsSize)
        assertFalse(viewModel.state.value.canStart)
    }

    @Test
    fun aPdfDeletedOutsideTheAppIsGone() = runTest {
        val viewModel = viewModel()

        repository.documents.value = emptyList()
        runCurrent()

        assertTrue(viewModel.state.value.isGone)
        assertFalse(viewModel.state.value.canStart)
    }

    private fun pdf(
        id: Long,
        sizeBytes: Long,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = "Bills.pdf",
        sizeBytes = sizeBytes,
        pageCount = 3,
        createdAt = Instant.parse("2026-11-15T10:00:00Z"),
        isLocked = false,
    )

    private inner class FakeMakePdfSmaller : MakePdfSmaller {
        var asked: Pair<PdfDocumentInfo, SmallerChoice>? = null
        val made = SmallerPdf(
            document = pdf(20, sizeBytes = 380_000),
            sizeBeforeBytes = 4_200_000,
            textBecamePictures = true,
        )

        override suspend fun makeSmaller(
            document: PdfDocumentInfo,
            choice: SmallerChoice,
            onProgress: (JobProgress) -> Unit,
        ): SmallerPdf {
            asked = document to choice
            onProgress(JobProgress(1, 3))
            return made
        }
    }

    private class FakeDocumentRepository : DocumentRepository {
        val documents = MutableStateFlow<List<PdfDocumentInfo>>(emptyList())

        override fun observeAll(): Flow<List<PdfDocumentInfo>> = documents

        override suspend fun get(id: Long): PdfDocumentInfo? =
            documents.value.firstOrNull { it.id == id }

        override suspend fun addCreated(
            saved: SavedPdf,
            pageCount: Int,
            isLocked: Boolean,
        ): PdfDocumentInfo = error("Not used by these tests")

        override suspend fun addOpened(uri: String): PdfDocumentInfo? =
            error("Not used by these tests")

        override suspend fun refresh() = Unit

        override suspend fun rename(
            id: Long,
            name: String,
        ): PdfDocumentInfo? = error("Not used by these tests")

        override suspend fun delete(ids: Collection<Long>) = error("Not used by these tests")
    }
}
