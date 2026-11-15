package io.github.zav.pdfbanao.feature.library

import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.SaveAs
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import java.io.FileNotFoundException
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
class LibraryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private val saveAs = FakeSaveAs()

    private val bills = pdf(1, "Bijli bill.pdf", sizeBytes = 300_000, secondsOld = 30)
    private val aadhaar = pdf(2, "aadhaar card.pdf", sizeBytes = 900_000, secondsOld = 20)
    private val marksheet = pdf(3, "Marksheet 2026.pdf", sizeBytes = 100_000, secondsOld = 10)

    /** A ViewModel whose state is being watched, as the screen does. */
    private fun TestScope.viewModel(): LibraryViewModel {
        val viewModel = LibraryViewModel(repository, JobRunner(backgroundScope), saveAs)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        return viewModel
    }

    private val LibraryViewModel.names get() = state.value.documents.map { it.name }

    // The list (task 3.1)

    @Test
    fun showsEveryPdfNewestFirst() = runTest {
        repository.documents.value = listOf(bills, aadhaar, marksheet)

        val viewModel = viewModel()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(3, state.totalCount)
        assertEquals(
            listOf("Marksheet 2026.pdf", "aadhaar card.pdf", "Bijli bill.pdf"),
            viewModel.names,
        )
    }

    @Test
    fun anEmptyListIsNotLoadingAnyMore() = runTest {
        val state = viewModel().state.value

        assertFalse(state.isLoading)
        assertEquals(0, state.totalCount)
    }

    @Test
    fun searchKeepsTheNamesWithTheWordsInAnyCapitals() = runTest {
        repository.documents.value = listOf(bills, aadhaar, marksheet)
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.QueryChange(" BILL "))
        runCurrent()

        assertEquals(listOf("Bijli bill.pdf"), viewModel.names)
        assertEquals(3, viewModel.state.value.totalCount)
        assertEquals(" BILL ", viewModel.state.value.query)
    }

    @Test
    fun sortByNameOrSize() = runTest {
        repository.documents.value = listOf(bills, aadhaar, marksheet)
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.SortChange(PdfSort.Name))
        runCurrent()
        assertEquals(
            listOf("aadhaar card.pdf", "Bijli bill.pdf", "Marksheet 2026.pdf"),
            viewModel.names,
        )

        viewModel.onEvent(LibraryEvent.SortChange(PdfSort.Biggest))
        runCurrent()
        assertEquals(
            listOf("aadhaar card.pdf", "Bijli bill.pdf", "Marksheet 2026.pdf"),
            viewModel.names,
        )
        assertEquals(PdfSort.Biggest, viewModel.state.value.sort)
    }

    @Test
    fun theListFollowsChanges() = runTest {
        val viewModel = viewModel()

        repository.documents.value = listOf(bills)
        runCurrent()

        assertEquals(listOf("Bijli bill.pdf"), viewModel.names)
    }

    @Test
    fun eachTimeTheScreenShowsTheListIsCheckedAgainstThePhone() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.Resumed)
        runCurrent()

        assertEquals(1, repository.refreshCount)
    }

    // Change name (task 3.2)

    @Test
    fun changeNameRenamesThePdf() = runTest {
        repository.documents.value = listOf(bills)
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.ChangeNameClick(bills))
        runCurrent()
        assertEquals(bills, viewModel.state.value.renaming)
        viewModel.onEvent(LibraryEvent.ChangeNameConfirm("Light bill"))
        runCurrent()

        assertNull(viewModel.state.value.renaming)
        assertEquals(listOf(bills.id to "Light bill"), repository.renamed)
        assertEquals(listOf("Light bill.pdf"), viewModel.names)
    }

    @Test
    fun aNameWithNothingLeftKeepsTheOldName() = runTest {
        repository.documents.value = listOf(bills)
        val viewModel = viewModel()
        viewModel.onEvent(LibraryEvent.ChangeNameClick(bills))

        viewModel.onEvent(LibraryEvent.ChangeNameConfirm("???"))
        runCurrent()

        assertTrue(repository.renamed.isEmpty())
        assertNull(viewModel.state.value.renaming)
    }

    @Test
    fun aProblemWhileRenamingIsShown() = runTest {
        repository.documents.value = listOf(bills)
        repository.failure = FileNotFoundException("Gone")
        val viewModel = viewModel()
        viewModel.onEvent(LibraryEvent.ChangeNameClick(bills))

        viewModel.onEvent(LibraryEvent.ChangeNameConfirm("Light bill"))
        runCurrent()

        assertEquals(AppError.FileNotFound, viewModel.state.value.error)
        viewModel.onEvent(LibraryEvent.ErrorShown)
        runCurrent()
        assertNull(viewModel.state.value.error)
    }

    // Delete

    @Test
    fun deleteAsksFirstThenDeletesAndSaysSo() = runTest {
        repository.documents.value = listOf(bills, aadhaar)
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.DeleteClick(bills))
        runCurrent()
        assertEquals(listOf(bills), viewModel.state.value.deleting)
        assertTrue(repository.deleted.isEmpty())
        viewModel.onEvent(LibraryEvent.DeleteConfirm)
        runCurrent()

        assertEquals(listOf(bills.id), repository.deleted)
        assertEquals(listOf("aadhaar card.pdf"), viewModel.names)
        assertEquals(LibraryNote.Deleted(1), viewModel.state.value.note)
        assertTrue(viewModel.state.value.deleting.isEmpty())
    }

    @Test
    fun cancelDeletesNothing() = runTest {
        repository.documents.value = listOf(bills)
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.DeleteClick(bills))
        viewModel.onEvent(LibraryEvent.DeleteDismiss)
        runCurrent()

        assertTrue(viewModel.state.value.deleting.isEmpty())
        assertTrue(repository.deleted.isEmpty())
    }

    // PDFs opened from elsewhere (task 3.4)

    @Test
    fun aPickedPdfIsAddedThenOpened() = runTest {
        val picked = opened(4, "Ration card.pdf")
        repository.opened = picked
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.PdfPick(picked.uri))
        runCurrent()

        assertEquals(listOf(picked.uri), repository.openedUris)
        assertEquals(picked, viewModel.state.value.openNow)
        viewModel.onEvent(LibraryEvent.OpenNowDone)
        runCurrent()
        assertNull(viewModel.state.value.openNow)
    }

    @Test
    fun aPickedPdfThatCanNotBeKeptSaysSo() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.PdfPick("content://elsewhere/1"))
        runCurrent()

        assertNull(viewModel.state.value.openNow)
        assertEquals(AppError.FileNotFound, viewModel.state.value.error)
    }

    @Test
    fun aPickedFileThatCanNotBeOpenedSaysSo() = runTest {
        repository.failure = FileNotFoundException("Gone")
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.PdfPick("content://elsewhere/1"))
        runCurrent()

        assertNull(viewModel.state.value.openNow)
        assertEquals(AppError.FileNotFound, viewModel.state.value.error)
    }

    @Test
    fun removingPdfsOpenedFromElsewhereSaysRemoved() = runTest {
        val card = opened(4, "Ration card.pdf")
        repository.documents.value = listOf(bills, card)
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.DeleteClick(card))
        runCurrent()
        assertEquals(listOf(card), viewModel.state.value.deleting)
        viewModel.onEvent(LibraryEvent.DeleteConfirm)
        runCurrent()

        assertEquals(listOf(card.id), repository.deleted)
        assertEquals(LibraryNote.Removed(1), viewModel.state.value.note)
    }

    @Test
    fun deletingSomePdfsOpenedFromElsewhereSaysDeleted() = runTest {
        val card = opened(4, "Ration card.pdf")
        repository.documents.value = listOf(bills, card)
        val viewModel = viewModel()
        viewModel.onEvent(LibraryEvent.LongClick(bills))
        viewModel.onEvent(LibraryEvent.SelectionToggle(card))
        runCurrent()

        viewModel.onEvent(LibraryEvent.SelectionDeleteClick)
        viewModel.onEvent(LibraryEvent.DeleteConfirm)
        runCurrent()

        assertEquals(setOf(bills.id, card.id), repository.deleted.toSet())
        assertEquals(LibraryNote.Deleted(2), viewModel.state.value.note)
    }

    // Choosing several PDFs

    @Test
    fun aLongPressStartsChoosingAndTapsChooseMore() = runTest {
        repository.documents.value = listOf(bills, aadhaar, marksheet)
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.LongClick(bills))
        viewModel.onEvent(LibraryEvent.SelectionToggle(marksheet))
        runCurrent()
        assertTrue(viewModel.state.value.isSelecting)
        assertEquals(setOf(bills.id, marksheet.id), viewModel.state.value.selectedIds)

        viewModel.onEvent(LibraryEvent.SelectionToggle(bills))
        runCurrent()
        assertEquals(setOf(marksheet.id), viewModel.state.value.selectedIds)

        viewModel.onEvent(LibraryEvent.SelectionClear)
        runCurrent()
        assertFalse(viewModel.state.value.isSelecting)
    }

    @Test
    fun theChosenPdfsAreDeletedTogether() = runTest {
        repository.documents.value = listOf(bills, aadhaar, marksheet)
        val viewModel = viewModel()
        viewModel.onEvent(LibraryEvent.LongClick(bills))
        viewModel.onEvent(LibraryEvent.SelectionToggle(aadhaar))
        runCurrent()

        viewModel.onEvent(LibraryEvent.SelectionDeleteClick)
        runCurrent()
        assertEquals(setOf(bills, aadhaar), viewModel.state.value.deleting.toSet())
        viewModel.onEvent(LibraryEvent.DeleteConfirm)
        runCurrent()

        assertEquals(setOf(bills.id, aadhaar.id), repository.deleted.toSet())
        assertEquals(LibraryNote.Deleted(2), viewModel.state.value.note)
        assertFalse(viewModel.state.value.isSelecting)
    }

    @Test
    fun aChosenPdfDeletedOutsideTheAppIsNoLongerChosen() = runTest {
        repository.documents.value = listOf(bills, aadhaar)
        val viewModel = viewModel()
        viewModel.onEvent(LibraryEvent.LongClick(bills))
        runCurrent()

        repository.documents.value = listOf(aadhaar)
        runCurrent()

        assertFalse(viewModel.state.value.isSelecting)
    }

    // Save as and details

    @Test
    fun saveAsCopiesThePdfWhereTheUserPicked() = runTest {
        repository.documents.value = listOf(bills)
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.SaveAsClick(bills))
        viewModel.onEvent(LibraryEvent.SaveAsPick("content://downloads/9"))
        runCurrent()

        assertEquals(listOf(bills.uri to "content://downloads/9"), saveAs.copies)
        assertEquals(LibraryNote.CopySaved, viewModel.state.value.note)
        assertFalse(viewModel.state.value.isSavingCopy)
    }

    @Test
    fun aPickWithoutSaveAsCopiesNothing() = runTest {
        // For example after Android closed and reopened the app while "save to" was open.
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.SaveAsPick("content://downloads/9"))
        runCurrent()

        assertTrue(saveAs.copies.isEmpty())
    }

    @Test
    fun detailsOpenAndClose() = runTest {
        repository.documents.value = listOf(bills)
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.DetailsClick(bills))
        runCurrent()
        assertEquals(bills, viewModel.state.value.details)

        viewModel.onEvent(LibraryEvent.DetailsDismiss)
        runCurrent()
        assertNull(viewModel.state.value.details)
    }

    private fun pdf(
        id: Long,
        name: String,
        sizeBytes: Long,
        secondsOld: Long,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = name,
        sizeBytes = sizeBytes,
        pageCount = 1,
        createdAt = Instant.parse("2026-11-14T10:00:00Z").minusSeconds(secondsOld),
        isLocked = false,
    )

    /** A PDF opened from elsewhere, already in the list. */
    private fun opened(
        id: Long,
        name: String,
    ) = pdf(id, name, sizeBytes = 200_000, secondsOld = 5).copy(
        uri = "content://com.android.externalstorage.documents/document/$id",
        isImported = true,
    )

    private class FakeDocumentRepository : DocumentRepository {
        val documents = MutableStateFlow<List<PdfDocumentInfo>>(emptyList())
        var refreshCount = 0
        val renamed = mutableListOf<Pair<Long, String>>()
        val deleted = mutableListOf<Long>()
        var failure: Exception? = null

        /** What [addOpened] gives back: null when Android doesn't let the app keep the PDF. */
        var opened: PdfDocumentInfo? = null
        val openedUris = mutableListOf<String>()

        override fun observeAll(): Flow<List<PdfDocumentInfo>> = documents

        override suspend fun get(id: Long): PdfDocumentInfo? = documents.value.firstOrNull {
            it.id ==
                id
        }

        override suspend fun addCreated(
            saved: SavedPdf,
            pageCount: Int,
            isLocked: Boolean,
        ): PdfDocumentInfo = error("Not used by these tests")

        override suspend fun addOpened(uri: String): PdfDocumentInfo? {
            failure?.let { throw it }
            openedUris += uri
            return opened
        }

        override suspend fun refresh() {
            refreshCount++
        }

        override suspend fun rename(
            id: Long,
            name: String,
        ): PdfDocumentInfo? {
            failure?.let { throw it }
            renamed += id to name
            documents.update { all ->
                all.map {
                    if (it.id ==
                        id
                    ) {
                        it.copy(name = "$name.pdf")
                    } else {
                        it
                    }
                }
            }
            return get(id)
        }

        override suspend fun delete(ids: Collection<Long>) {
            failure?.let { throw it }
            deleted += ids
            documents.update { all -> all.filter { it.id !in ids } }
        }
    }

    private class FakeSaveAs : SaveAs {
        val copies = mutableListOf<Pair<String, String>>()

        override suspend fun copy(
            fromUri: String,
            toUri: String,
        ) {
            copies += fromUri to toUri
        }
    }
}
