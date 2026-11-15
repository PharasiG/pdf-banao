package io.github.zav.pdfbanao.feature.tools.pick

import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.tools.MainDispatcherRule
import io.github.zav.pdfbanao.feature.tools.PdfTool
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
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
class PickPdfsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()

    private val bills = pdf(1, "Bills.pdf")
    private val marksheet = pdf(2, "Marksheet.pdf")
    private val statement = pdf(3, "Statement.pdf").copy(isLocked = true, pageCount = 0)

    /** A ViewModel whose state is being watched, as the screen does. */
    private fun TestScope.viewModel(
        tool: PdfTool,
        isAdding: Boolean = false,
    ): PickPdfsViewModel {
        val viewModel = PickPdfsViewModel(tool, isAdding, repository, JobRunner(backgroundScope))
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        return viewModel
    }

    @Test
    fun showsTheToolAndMyPdfs() = runTest {
        repository.documents.value = listOf(marksheet, bills)

        val state = viewModel(PdfTool.MakeSmaller).state.value

        assertEquals(PdfTool.MakeSmaller, state.tool)
        assertFalse(state.isLoading)
        assertEquals(listOf(marksheet, bills), state.documents)
    }

    // A tool for one PDF

    @Test
    fun aTapPicksThePdf() = runTest {
        repository.documents.value = listOf(marksheet, bills)
        val viewModel = viewModel(PdfTool.MakeSmaller)

        viewModel.onEvent(PickPdfsEvent.PdfClick(bills))
        runCurrent()

        assertEquals(listOf(bills), viewModel.state.value.picked)
        viewModel.onEvent(PickPdfsEvent.PickedHandled)
        runCurrent()
        assertNull(viewModel.state.value.picked)
    }

    @Test
    fun aLockedPdfIsNotPickedAndANoteSaysWhy() = runTest {
        repository.documents.value = listOf(statement)
        val viewModel = viewModel(PdfTool.MakeSmaller)

        viewModel.onEvent(PickPdfsEvent.PdfClick(statement))
        runCurrent()

        assertNull(viewModel.state.value.picked)
        assertEquals(statement, viewModel.state.value.refusedPdf)
        viewModel.onEvent(PickPdfsEvent.RefusedNoteShown)
        runCurrent()
        assertNull(viewModel.state.value.refusedPdf)
    }

    @Test
    fun lockWithPasswordDoesNotPickAPdfThatIsAlreadyLocked() = runTest {
        repository.documents.value = listOf(statement, bills)
        val viewModel = viewModel(PdfTool.Lock)

        viewModel.onEvent(PickPdfsEvent.PdfClick(statement))
        runCurrent()

        assertNull(viewModel.state.value.picked)
        assertEquals(statement, viewModel.state.value.refusedPdf)

        viewModel.onEvent(PickPdfsEvent.PdfClick(bills))
        runCurrent()

        assertEquals(listOf(bills), viewModel.state.value.picked)
    }

    @Test
    fun removePasswordPicksALockedPdf() = runTest {
        repository.documents.value = listOf(statement)
        val viewModel = viewModel(PdfTool.Unlock)

        viewModel.onEvent(PickPdfsEvent.PdfClick(statement))
        runCurrent()

        assertEquals(listOf(statement), viewModel.state.value.picked)
    }

    @Test
    fun removePasswordShowsOnlyTheLockedPdfs() = runTest {
        repository.documents.value = listOf(marksheet, statement, bills)

        val state = viewModel(PdfTool.Unlock).state.value

        assertEquals(listOf(statement), state.documents)
    }

    @Test
    fun removePasswordDoesNotPickAPdfFromThePhoneWithoutAPassword() = runTest {
        val viewModel = viewModel(PdfTool.Unlock)
        repository.opened = bills

        viewModel.onEvent(PickPdfsEvent.FromPhonePick("content://elsewhere/1"))
        runCurrent()

        assertNull(viewModel.state.value.picked)
        assertEquals(bills, viewModel.state.value.refusedPdf)
    }

    @Test
    fun aPdfFromThePhoneIsAddedToMyPdfsAndPicked() = runTest {
        val viewModel = viewModel(PdfTool.MakeSmaller)
        repository.opened = bills

        viewModel.onEvent(PickPdfsEvent.FromPhonePick("content://elsewhere/1"))
        runCurrent()

        assertEquals(listOf("content://elsewhere/1"), repository.openedUris)
        assertEquals(listOf(bills), viewModel.state.value.picked)
        assertFalse(viewModel.state.value.isAddingFromPhone)
    }

    @Test
    fun aPdfFromThePhoneTheAppCanNotKeepSaysSo() = runTest {
        val viewModel = viewModel(PdfTool.MakeSmaller)

        viewModel.onEvent(PickPdfsEvent.FromPhonePick("content://elsewhere/1"))
        runCurrent()

        assertNull(viewModel.state.value.picked)
        assertEquals(AppError.FileNotFound, viewModel.state.value.error)
    }

    // Join: several PDFs

    @Test
    fun tapsChooseInOrderAndNextGoesOnOnceThereAreEnough() = runTest {
        repository.documents.value = listOf(marksheet, bills)
        val viewModel = viewModel(PdfTool.Join)

        viewModel.onEvent(PickPdfsEvent.PdfClick(bills))
        viewModel.onEvent(PickPdfsEvent.NextClick)
        runCurrent()
        assertFalse(viewModel.state.value.canGoOn)
        assertNull(viewModel.state.value.picked)
        viewModel.onEvent(PickPdfsEvent.PdfClick(marksheet))
        viewModel.onEvent(PickPdfsEvent.NextClick)
        runCurrent()

        // In the order they were tapped, not the list's order.
        assertEquals(listOf(bills, marksheet), viewModel.state.value.picked)
    }

    @Test
    fun addingToJoinNeedsOnlyOnePdf() = runTest {
        repository.documents.value = listOf(marksheet, bills)
        val viewModel = viewModel(PdfTool.Join, isAdding = true)

        viewModel.onEvent(PickPdfsEvent.PdfClick(bills))
        viewModel.onEvent(PickPdfsEvent.NextClick)
        runCurrent()

        assertEquals(listOf(bills), viewModel.state.value.picked)
    }

    @Test
    fun aSecondTapUnchooses() = runTest {
        repository.documents.value = listOf(marksheet, bills)
        val viewModel = viewModel(PdfTool.Join)

        viewModel.onEvent(PickPdfsEvent.PdfClick(bills))
        viewModel.onEvent(PickPdfsEvent.PdfClick(marksheet))
        viewModel.onEvent(PickPdfsEvent.PdfClick(bills))
        runCurrent()

        assertEquals(listOf(marksheet.id), viewModel.state.value.selectedIds)
        assertNull(viewModel.state.value.picked)
    }

    @Test
    fun aPdfFromThePhoneIsChosenAndStaysChosen() = runTest {
        repository.documents.value = listOf(bills)
        val viewModel = viewModel(PdfTool.Join)
        viewModel.onEvent(PickPdfsEvent.PdfClick(bills))
        repository.opened = bills

        // The same PDF picked again on the phone: still chosen, not un-chosen.
        viewModel.onEvent(PickPdfsEvent.FromPhonePick(bills.uri))
        runCurrent()

        assertEquals(listOf(bills.id), viewModel.state.value.selectedIds)
    }

    @Test
    fun aChosenPdfDeletedOutsideTheAppIsNoLongerChosen() = runTest {
        repository.documents.value = listOf(marksheet, bills)
        val viewModel = viewModel(PdfTool.Join)
        viewModel.onEvent(PickPdfsEvent.PdfClick(bills))
        runCurrent()

        repository.documents.value = listOf(marksheet)
        runCurrent()

        assertTrue(viewModel.state.value.selectedIds.isEmpty())
    }

    @Test
    fun showingTheScreenAgainChecksTheFiles() = runTest {
        val viewModel = viewModel(PdfTool.MakeSmaller)

        viewModel.onEvent(PickPdfsEvent.Resumed)
        runCurrent()

        assertEquals(1, repository.refreshCount)
    }

    private fun pdf(
        id: Long,
        name: String,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = name,
        sizeBytes = 200_000,
        pageCount = 2,
        createdAt = Instant.parse("2026-11-15T10:00:00Z").minusSeconds(id),
        isLocked = false,
    )

    private class FakeDocumentRepository : DocumentRepository {
        val documents = MutableStateFlow<List<PdfDocumentInfo>>(emptyList())
        var refreshCount = 0

        /** What [addOpened] gives back, and adds to the list: null when it can't be kept. */
        var opened: PdfDocumentInfo? = null
        val openedUris = mutableListOf<String>()

        override fun observeAll(): Flow<List<PdfDocumentInfo>> = documents

        override suspend fun get(id: Long): PdfDocumentInfo? =
            documents.value.firstOrNull { it.id == id }

        override suspend fun addCreated(
            saved: SavedPdf,
            pageCount: Int,
            isLocked: Boolean,
        ): PdfDocumentInfo = error("Not used by these tests")

        override suspend fun addOpened(uri: String): PdfDocumentInfo? {
            openedUris += uri
            val added = opened ?: return null
            documents.update { all -> if (added in all) all else listOf(added) + all }
            return added
        }

        override suspend fun refresh() {
            refreshCount++
        }

        override suspend fun rename(
            id: Long,
            name: String,
        ): PdfDocumentInfo? = error("Not used by these tests")

        override suspend fun delete(ids: Collection<Long>) = error("Not used by these tests")
    }
}
