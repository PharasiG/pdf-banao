package io.github.zav.pdfbanao.feature.create.done

import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.SaveAs
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.WhatsAppApp
import io.github.zav.pdfbanao.core.data.WhatsAppApps
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.create.MainDispatcherRule
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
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
class DoneViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val documents = FakeDocumentRepository()
    private val whatsAppApps = FakeWhatsAppApps()
    private val saveAs = FakeSaveAs()

    private fun TestScope.viewModel(
        documentId: Long = SAVED.id,
        madeSmaller: MadeSmaller? = null,
    ) = DoneViewModel(
        documentId,
        madeSmaller,
        documents,
        whatsAppApps,
        JobRunner(backgroundScope),
        saveAs,
    )

    @Test
    fun showsTheSavedPdf() = runTest {
        val viewModel = viewModel()
        runCurrent()

        assertEquals(SAVED, viewModel.state.value.document)
        assertFalse(viewModel.state.value.isGone)
    }

    @Test
    fun aPdfMadeSmallerKeepsWhatTheScreenSaysAboutIt() = runTest {
        val madeSmaller = MadeSmaller(sizeBeforeBytes = 4_200_000, textBecamePictures = true)

        val viewModel = viewModel(madeSmaller = madeSmaller)
        runCurrent()

        assertEquals(madeSmaller, viewModel.state.value.madeSmaller)
        assertEquals(SAVED, viewModel.state.value.document)
        assertNull(viewModel().state.value.madeSmaller)
    }

    @Test
    fun aPdfNoLongerInMyPdfsIsGone() = runTest {
        val viewModel = viewModel(documentId = 99)
        runCurrent()

        assertNull(viewModel.state.value.document)
        assertTrue(viewModel.state.value.isGone)
    }

    @Test
    fun noWhatsAppButtonWithoutWhatsApp() = runTest {
        val viewModel = viewModel()

        assertEquals(emptyList<WhatsAppApp>(), viewModel.state.value.whatsAppApps)
    }

    @Test
    fun oneButtonForEachWhatsAppOnThePhone() = runTest {
        whatsAppApps.installed = listOf(WhatsAppApp.WhatsApp, WhatsAppApp.Business)

        val viewModel = viewModel()

        assertEquals(
            listOf(WhatsAppApp.WhatsApp, WhatsAppApp.Business),
            viewModel.state.value.whatsAppApps,
        )
    }

    @Test
    fun saveAsCopiesThePdfToThePickedPlaceAndSaysSo() = runTest {
        val viewModel = viewModel()
        runCurrent()

        viewModel.onEvent(DoneEvent.SaveAsPick("content://downloads/new.pdf"))
        runCurrent()

        assertEquals(listOf(SAVED.uri to "content://downloads/new.pdf"), saveAs.copies)
        assertFalse(viewModel.state.value.isSavingCopy)
        assertEquals(DoneNote.CopySaved, viewModel.state.value.note)

        viewModel.onEvent(DoneEvent.NoteShown)

        assertNull(viewModel.state.value.note)
    }

    @Test
    fun saveAsShowsItIsBusyWhileCopying() = runTest {
        saveAs.pause = CompletableDeferred()
        val viewModel = viewModel()
        runCurrent()

        viewModel.onEvent(DoneEvent.SaveAsPick("content://downloads/new.pdf"))
        runCurrent()

        assertTrue(viewModel.state.value.isSavingCopy)
        assertNull(viewModel.state.value.note)
    }

    @Test
    fun aSecondSaveAsWhileCopyingIsIgnored() = runTest {
        val pause = CompletableDeferred<Unit>()
        saveAs.pause = pause
        val viewModel = viewModel()
        runCurrent()

        viewModel.onEvent(DoneEvent.SaveAsPick("content://downloads/one.pdf"))
        runCurrent()
        viewModel.onEvent(DoneEvent.SaveAsPick("content://downloads/two.pdf"))
        pause.complete(Unit)
        runCurrent()

        assertEquals(1, saveAs.copies.size)
    }

    @Test
    fun saveAsProblemIsShownUntilTheMessageGoesAway() = runTest {
        saveAs.failure = IOException("write failed: ENOSPC (No space left on device)")
        val viewModel = viewModel()
        runCurrent()

        viewModel.onEvent(DoneEvent.SaveAsPick("content://downloads/new.pdf"))
        runCurrent()

        assertFalse(viewModel.state.value.isSavingCopy)
        assertEquals(AppError.StorageFull, viewModel.state.value.error)

        viewModel.onEvent(DoneEvent.ErrorShown)

        assertNull(viewModel.state.value.error)
    }

    @Test
    fun buttonsThatOpenOtherAppsChangeNothingHere() = runTest {
        val viewModel = viewModel()
        runCurrent()
        val before = viewModel.state.value

        listOf(
            DoneEvent.WhatsAppClick(WhatsAppApp.WhatsApp),
            DoneEvent.ShareClick,
            DoneEvent.SeePdfClick,
            DoneEvent.SaveAsClick,
            DoneEvent.PrintClick,
            DoneEvent.MakeAnotherClick,
        ).forEach(viewModel::onEvent)

        assertEquals(before, viewModel.state.value)
        assertTrue(saveAs.copies.isEmpty())
    }

    private class FakeDocumentRepository : DocumentRepository {
        override fun observeAll(): Flow<List<PdfDocumentInfo>> = emptyFlow()

        override suspend fun addOpened(uri: String): PdfDocumentInfo? =
            error("Not used by these tests")

        override suspend fun refresh() = Unit

        override suspend fun rename(
            id: Long,
            name: String,
        ): PdfDocumentInfo? = null

        override suspend fun delete(ids: Collection<Long>) = Unit

        override suspend fun get(id: Long): PdfDocumentInfo? = SAVED.takeIf { it.id == id }

        override suspend fun addCreated(
            saved: SavedPdf,
            pageCount: Int,
            isLocked: Boolean,
        ): PdfDocumentInfo = error("Not used")
    }

    private class FakeWhatsAppApps : WhatsAppApps {
        var installed = emptyList<WhatsAppApp>()

        override fun installed(): List<WhatsAppApp> = installed
    }

    private class FakeSaveAs : SaveAs {
        var pause: CompletableDeferred<Unit>? = null
        var failure: Exception? = null
        val copies = mutableListOf<Pair<String, String>>()

        override suspend fun copy(
            fromUri: String,
            toUri: String,
        ) {
            copies += fromUri to toUri
            pause?.await()
            failure?.let { throw it }
        }
    }

    private companion object {
        val SAVED = PdfDocumentInfo(
            id = 7,
            uri = "content://media/external_primary/file/7",
            name = "Bills.pdf",
            sizeBytes = 2_400_000,
            pageCount = 12,
            createdAt = Instant.EPOCH,
            isLocked = false,
        )
    }
}
