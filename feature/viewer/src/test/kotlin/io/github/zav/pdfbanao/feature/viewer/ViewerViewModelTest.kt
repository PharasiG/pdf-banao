package io.github.zav.pdfbanao.feature.viewer

import android.graphics.Bitmap
import androidx.lifecycle.ViewModelStore
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.PdfFileState
import io.github.zav.pdfbanao.core.data.PdfFiles
import io.github.zav.pdfbanao.core.data.SaveToMyPdfs
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.OpenedPdf
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import io.github.zav.pdfbanao.core.pdf.PdfRendererService
import io.github.zav.pdfbanao.core.pdf.UnreadablePdfException
import io.github.zav.pdfbanao.core.ui.component.ToolLook
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
class ViewerViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val renderer = FakeRenderer()
    private val documents = FakeDocumentRepository()
    private val files = FakePdfFiles()
    private val saveToMyPdfs = FakeSaveToMyPdfs(documents)
    private val storagePermission = FakeStoragePermission()
    private val uri = "content://media/external_primary/file/7"

    private fun TestScope.viewModel(
        name: String = "Bills.pdf",
        isFromAnotherApp: Boolean = false,
    ): ViewerViewModel = ViewerViewModel(
        uri,
        name,
        isFromAnotherApp,
        renderer,
        JobRunner(backgroundScope),
        documents,
        files,
        saveToMyPdfs,
        storagePermission,
    ).also { runCurrent() }

    @Test
    fun opensThePdfAndShowsItsPages() = runTest {
        val viewModel = viewModel()

        val state = viewModel.state.value
        assertEquals("Bills.pdf", state.name)
        assertFalse(state.isOpening)
        assertEquals(3, state.pageCount)
        assertEquals(listOf(uri to null), renderer.opened)
    }

    @Test
    fun whileOpeningItSaysSo() = runTest {
        renderer.waitBeforeOpening = true
        val viewModel = viewModel()

        assertTrue(viewModel.state.value.isOpening)
    }

    @Test
    fun aLockedPdfAsksForItsPasswordAndOpensWithIt() = runTest {
        renderer.password = "test123"
        val viewModel = viewModel()
        assertEquals(PasswordPrompt.Asking, viewModel.state.value.passwordPrompt)

        viewModel.onEvent(ViewerEvent.PasswordConfirm("test123"))
        runCurrent()

        assertNull(viewModel.state.value.passwordPrompt)
        assertEquals(3, viewModel.state.value.pageCount)
        assertEquals(uri to "test123", renderer.opened.last())
    }

    @Test
    fun aWrongPasswordAsksAgain() = runTest {
        renderer.password = "test123"
        val viewModel = viewModel()

        viewModel.onEvent(ViewerEvent.PasswordConfirm("wrong"))
        runCurrent()

        assertEquals(PasswordPrompt.WrongPassword, viewModel.state.value.passwordPrompt)
        assertEquals(0, viewModel.state.value.pageCount)
    }

    @Test
    fun anEmptyPasswordIsNotTried() = runTest {
        renderer.password = "test123"
        val viewModel = viewModel()

        viewModel.onEvent(ViewerEvent.PasswordConfirm(""))
        runCurrent()

        assertEquals(1, renderer.opened.size)
    }

    @Test
    fun aFileThatIsNotAPdfShowsWhy() = runTest {
        renderer.failure = UnreadablePdfException(IOException("Not a PDF"))

        val viewModel = viewModel()

        assertEquals(AppError.NotAPdf, viewModel.state.value.problem)
        assertFalse(viewModel.state.value.isOpening)
    }

    @Test
    fun goToPageScrollsThereOnce() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(ViewerEvent.GoToPageClick)
        assertTrue(viewModel.state.value.showGoToPage)
        viewModel.onEvent(ViewerEvent.GoToPageConfirm(3))

        assertFalse(viewModel.state.value.showGoToPage)
        assertEquals(2, viewModel.state.value.jumpToPage)
        viewModel.onEvent(ViewerEvent.JumpDone)
        assertNull(viewModel.state.value.jumpToPage)
    }

    @Test
    fun aPageThatDoesNotExistIsNotGoneTo() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ViewerEvent.GoToPageClick)

        viewModel.onEvent(ViewerEvent.GoToPageConfirm(4))
        viewModel.onEvent(ViewerEvent.GoToPageConfirm(0))

        assertTrue(viewModel.state.value.showGoToPage)
        assertNull(viewModel.state.value.jumpToPage)
    }

    @Test
    fun aPageThatCannotBeDrawnIsLeftWhite() = runTest {
        val viewModel = viewModel()
        renderer.page.renderFailure = IOException("Damaged page")

        assertNull(viewModel.pagePicture(0, widthPx = 100))
    }

    @Test
    fun beforeThePdfIsOpenNoPageIsDrawn() = runTest {
        renderer.waitBeforeOpening = true
        val viewModel = viewModel()

        assertNull(viewModel.pagePicture(0, widthPx = 100))
    }

    // A PDF from another app (task 3.4)

    @Test
    fun aPdfFromTheListIsNotAddedAgain() = runTest {
        viewModel()

        assertTrue(documents.added.isEmpty())
    }

    @Test
    fun aPdfFromAnotherAppIsKeptInMyPdfsAndShowsItsName() = runTest {
        documents.addedPdf = pdfInList("Ration card.pdf")

        val viewModel = viewModel(name = "", isFromAnotherApp = true)

        assertEquals(listOf(uri), documents.added)
        assertEquals("Ration card.pdf", viewModel.state.value.name)
        assertEquals(3, viewModel.state.value.pageCount)
    }

    @Test
    fun aPdfAndroidDoesNotLetTheAppKeepStillShowsItsName() = runTest {
        files.state = PdfFileState("Letter.pdf", 50_000)

        val viewModel = viewModel(name = "", isFromAnotherApp = true)

        assertEquals("Letter.pdf", viewModel.state.value.name)
        assertEquals(3, viewModel.state.value.pageCount)
    }

    @Test
    fun aFileFromAnotherAppThatIsNotAPdfSaysWhy() = runTest {
        documents.failure = UnreadablePdfException(IOException("Not a PDF"))
        renderer.failure = UnreadablePdfException(IOException("Not a PDF"))
        files.state = PdfFileState("Photo.jpg", 50_000)

        val viewModel = viewModel(name = "", isFromAnotherApp = true)

        val state = viewModel.state.value
        assertEquals("Photo.jpg", state.name)
        assertEquals(AppError.NotAPdf, state.problem)
    }

    // The Tools button (task 5b.5)

    @Test
    fun aPdfInMyPdfsOffersItsTools() = runTest {
        documents.all.value = listOf(pdfInList("Bills.pdf"))

        val state = viewModel().state.value

        assertEquals(pdfInList("Bills.pdf"), state.document)
        assertEquals(
            listOf(
                ToolLook.MakeSmaller,
                ToolLook.Join,
                ToolLook.ArrangePages,
                ToolLook.TakeOutPages,
                ToolLook.RemovePages,
                ToolLook.PdfToPhotos,
                ToolLook.Lock,
                ToolLook.Sign,
                ToolLook.WriteOnCopies,
                ToolLook.PageNumbers,
            ),
            state.tools,
        )
    }

    @Test
    fun aLockedPdfOffersOnlyRemovePassword() = runTest {
        documents.all.value = listOf(pdfInList("Bank.pdf").copy(isLocked = true))
        renderer.password = "test123"
        val viewModel = viewModel()
        assertTrue("no tools before it is open", viewModel.state.value.tools.isEmpty())

        viewModel.onEvent(ViewerEvent.PasswordConfirm("test123"))
        runCurrent()

        assertEquals(listOf(ToolLook.Unlock), viewModel.state.value.tools)
    }

    @Test
    fun aPdfThatIsNotFromAnotherAppAndNotInMyPdfsOffersNothing() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(ViewerEvent.ToolsClick)
        viewModel.onEvent(ViewerEvent.SaveClick)
        runCurrent()

        val state = viewModel.state.value
        assertNull(state.document)
        assertTrue(state.tools.isEmpty())
        assertFalse(state.showTools)
        assertFalse(state.showSaveButton)
        assertTrue(saveToMyPdfs.saved.isEmpty())
    }

    @Test
    fun aPdfFromAnotherAppKeptUnderAnotherAddressStillOffersTools() = runTest {
        // The same file was already in My PDFs with the app's own address (decision 020).
        val same = pdfInList("Ration card.pdf").copy(id = 9, uri = "content://media/file/9")
        documents.addedPdf = same
        documents.all.value = listOf(same)

        val viewModel = viewModel(name = "", isFromAnotherApp = true)

        assertEquals(same, viewModel.state.value.document)
        assertTrue(viewModel.state.value.tools.isNotEmpty())
    }

    @Test
    fun aToolOnAPdfInMyPdfsOpensOnItOnce() = runTest {
        documents.all.value = listOf(pdfInList("Bills.pdf"))
        val viewModel = viewModel()

        viewModel.onEvent(ViewerEvent.ToolClick(ToolLook.MakeSmaller))
        runCurrent()

        assertEquals(ToolToOpen(ToolLook.MakeSmaller, 1), viewModel.state.value.toolToOpen)
        assertTrue(saveToMyPdfs.saved.isEmpty())
        viewModel.onEvent(ViewerEvent.ToolOpened)
        assertNull(viewModel.state.value.toolToOpen)
    }

    @Test
    fun aToolTheListDoesNotOfferDoesNothing() = runTest {
        documents.all.value = listOf(pdfInList("Bank.pdf").copy(isLocked = true))
        renderer.password = "test123"
        val viewModel = viewModel()
        viewModel.onEvent(ViewerEvent.PasswordConfirm("test123"))
        runCurrent()

        viewModel.onEvent(ViewerEvent.ToolClick(ToolLook.MakeSmaller))
        runCurrent()

        assertNull(viewModel.state.value.toolToOpen)
    }

    @Test
    fun theToolsOpenAndCloseAndATapClosesThem() = runTest {
        documents.all.value = listOf(pdfInList("Bills.pdf"))
        val viewModel = viewModel()

        viewModel.onEvent(ViewerEvent.ToolsClick)
        runCurrent()
        assertTrue(viewModel.state.value.showTools)
        viewModel.onEvent(ViewerEvent.ToolsDismiss)
        runCurrent()
        assertFalse(viewModel.state.value.showTools)
        viewModel.onEvent(ViewerEvent.ToolsClick)
        viewModel.onEvent(ViewerEvent.ToolClick(ToolLook.RemovePages))
        runCurrent()

        assertFalse(viewModel.state.value.showTools)
    }

    // Save to My PDFs, and tools for a PDF from WhatsApp (question 14)

    /** A PDF from another app that Android doesn't let the app keep, like one from WhatsApp. */
    private fun TestScope.pdfFromWhatsApp(): ViewerViewModel {
        files.state = PdfFileState("Admission form.pdf", 50_000)
        return viewModel(name = "", isFromAnotherApp = true)
    }

    @Test
    fun aPdfFromAnotherAppThatIsNotKeptOffersSaveAndTheTools() = runTest {
        val state = pdfFromWhatsApp().state.value

        assertNull(state.document)
        assertTrue(state.canSaveCopy)
        assertTrue(state.showSaveButton)
        assertEquals(toolsFor(isLocked = false), state.tools)
    }

    @Test
    fun saveIsNotOfferedBeforeThePdfIsOpenOrWhenItCannotBeOpened() = runTest {
        renderer.waitBeforeOpening = true
        assertFalse("while opening", pdfFromWhatsApp().state.value.showSaveButton)

        renderer.waitBeforeOpening = false
        renderer.failure = UnreadablePdfException(IOException("Not a PDF"))
        val notAPdf = pdfFromWhatsApp().state.value
        assertFalse("not a PDF", notAPdf.showSaveButton)
        assertTrue(notAPdf.tools.isEmpty())
    }

    @Test
    fun aPdfFromAnotherAppAlreadyInMyPdfsIsNotSavedAgain() = runTest {
        // Saved before: the copy has the same name and size, so addOpened finds it (decision 020).
        val copy = pdfInList("Admission form.pdf").copy(id = 4, uri = "content://media/file/4")
        documents.addedPdf = copy
        documents.all.value = listOf(copy)

        val state = viewModel(name = "", isFromAnotherApp = true).state.value

        assertEquals(copy, state.document)
        assertFalse(state.canSaveCopy)
        assertFalse(state.showSaveButton)
    }

    @Test
    fun saveKeepsACopyInMyPdfsAndSaysSo() = runTest {
        saveToMyPdfs.wait = CompletableDeferred()
        val viewModel = pdfFromWhatsApp()

        viewModel.onEvent(ViewerEvent.SaveClick)
        runCurrent()
        assertTrue(viewModel.state.value.isSaving)
        assertTrue("the button says Saving…", viewModel.state.value.showSaveButton)
        saveToMyPdfs.wait?.complete(Unit)
        runCurrent()

        val state = viewModel.state.value
        assertEquals(listOf(uri), saveToMyPdfs.saved)
        assertEquals(saveToMyPdfs.copy, state.document)
        assertFalse(state.isSaving)
        assertFalse(state.canSaveCopy)
        assertFalse(state.showSaveButton)
        assertTrue(state.showSaved)
        assertNull(state.toolToOpen)
        assertEquals("the tools now work on the copy", toolsFor(isLocked = false), state.tools)
        viewModel.onEvent(ViewerEvent.NoteShown)
        assertFalse(viewModel.state.value.showSaved)
    }

    @Test
    fun aSecondTapWhileSavingDoesNotSaveTwice() = runTest {
        saveToMyPdfs.wait = CompletableDeferred()
        val viewModel = pdfFromWhatsApp()

        viewModel.onEvent(ViewerEvent.SaveClick)
        runCurrent()
        viewModel.onEvent(ViewerEvent.SaveClick)
        saveToMyPdfs.wait?.complete(Unit)
        runCurrent()

        assertEquals(1, saveToMyPdfs.saved.size)
    }

    @Test
    fun aToolSavesTheCopyFirstThenOpensOnIt() = runTest {
        saveToMyPdfs.wait = CompletableDeferred()
        val viewModel = pdfFromWhatsApp()
        viewModel.onEvent(ViewerEvent.ToolsClick)

        viewModel.onEvent(ViewerEvent.ToolClick(ToolLook.Sign))
        runCurrent()
        assertFalse("the list closes", viewModel.state.value.showTools)
        assertTrue(viewModel.state.value.isSaving)
        assertNull("not before it is saved", viewModel.state.value.toolToOpen)
        saveToMyPdfs.wait?.complete(Unit)
        runCurrent()

        val state = viewModel.state.value
        assertEquals(listOf(uri), saveToMyPdfs.saved)
        assertEquals(ToolToOpen(ToolLook.Sign, saveToMyPdfs.copy.id), state.toolToOpen)
        assertFalse("the tool opens instead of the note", state.showSaved)
    }

    @Test
    fun aToolTappedWhileSavingOpensOnceSaved() = runTest {
        saveToMyPdfs.wait = CompletableDeferred()
        val viewModel = pdfFromWhatsApp()

        viewModel.onEvent(ViewerEvent.SaveClick)
        runCurrent()
        viewModel.onEvent(ViewerEvent.ToolClick(ToolLook.Join))
        saveToMyPdfs.wait?.complete(Unit)
        runCurrent()

        assertEquals(1, saveToMyPdfs.saved.size)
        assertEquals(
            ToolToOpen(ToolLook.Join, saveToMyPdfs.copy.id),
            viewModel.state.value.toolToOpen,
        )
    }

    @Test
    fun aLockedPdfFromAnotherAppOffersOnlyRemovePassword() = runTest {
        renderer.password = "test123"
        val viewModel = pdfFromWhatsApp()
        assertFalse(viewModel.state.value.showSaveButton)

        viewModel.onEvent(ViewerEvent.PasswordConfirm("test123"))
        runCurrent()

        assertTrue(viewModel.state.value.showSaveButton)
        assertEquals(listOf(ToolLook.Unlock), viewModel.state.value.tools)
    }

    @Test
    fun aCopyThatCannotBeSavedSaysWhyAndCanBeTriedAgain() = runTest {
        saveToMyPdfs.failure = IOException("No space left on device")
        val viewModel = pdfFromWhatsApp()
        viewModel.onEvent(ViewerEvent.ToolClick(ToolLook.Lock))
        runCurrent()

        val state = viewModel.state.value
        assertEquals(AppError.StorageFull, state.saveError)
        assertFalse(state.isSaving)
        assertTrue(state.showSaveButton)
        assertNull("no tool opens", state.toolToOpen)
        viewModel.onEvent(ViewerEvent.NoteShown)
        assertNull(viewModel.state.value.saveError)

        saveToMyPdfs.failure = null
        viewModel.onEvent(ViewerEvent.SaveClick)
        runCurrent()
        assertNull("the failed tool doesn't open later", viewModel.state.value.toolToOpen)
        assertTrue(viewModel.state.value.showSaved)
    }

    @Test
    fun onAndroid8And9TheStoragePermissionIsAskedFirst() = runTest {
        storagePermission.missing = "android.permission.WRITE_EXTERNAL_STORAGE"
        val viewModel = pdfFromWhatsApp()

        viewModel.onEvent(ViewerEvent.ToolClick(ToolLook.PageNumbers))
        runCurrent()
        assertEquals(storagePermission.missing, viewModel.state.value.permissionToAsk)
        viewModel.onEvent(ViewerEvent.PermissionAsked)
        assertNull(viewModel.state.value.permissionToAsk)
        assertTrue("not before the answer", saveToMyPdfs.saved.isEmpty())

        viewModel.onEvent(ViewerEvent.PermissionResult(isGranted = true))
        runCurrent()

        assertEquals(listOf(uri), saveToMyPdfs.saved)
        assertEquals(
            ToolToOpen(ToolLook.PageNumbers, saveToMyPdfs.copy.id),
            viewModel.state.value.toolToOpen,
        )
    }

    @Test
    fun aRefusedPermissionSavesNothingAndSaysWhy() = runTest {
        storagePermission.missing = "android.permission.WRITE_EXTERNAL_STORAGE"
        val viewModel = pdfFromWhatsApp()
        viewModel.onEvent(ViewerEvent.ToolClick(ToolLook.PageNumbers))
        viewModel.onEvent(ViewerEvent.PermissionAsked)

        viewModel.onEvent(ViewerEvent.PermissionResult(isGranted = false))
        runCurrent()

        val state = viewModel.state.value
        assertTrue(saveToMyPdfs.saved.isEmpty())
        assertTrue(state.showPermissionNeeded)
        assertNull(state.toolToOpen)
        assertTrue("Save can be tapped again", state.showSaveButton)
        viewModel.onEvent(ViewerEvent.NoteShown)
        assertFalse(viewModel.state.value.showPermissionNeeded)
    }

    @Test
    fun leavingClosesThePdf() = runTest {
        val viewModel = viewModel()

        ViewModelStore().apply { put("viewer", viewModel) }.clear()
        runCurrent()

        assertTrue(renderer.page.isClosed)
    }

    private fun pdfInList(name: String) = PdfDocumentInfo(
        id = 1,
        uri = uri,
        name = name,
        sizeBytes = 50_000,
        pageCount = 3,
        createdAt = Instant.parse("2026-11-14T10:00:00Z"),
        isLocked = false,
        isImported = true,
    )

    /** Adds every PDF it is given as [addedPdf], or fails with [failure]. */
    private class FakeDocumentRepository : DocumentRepository {
        var addedPdf: PdfDocumentInfo? = null
        var failure: Exception? = null
        val added = mutableListOf<String>()

        override suspend fun addOpened(uri: String): PdfDocumentInfo? {
            added += uri
            failure?.let { throw it }
            return addedPdf
        }

        /** My PDFs: empty unless a test fills it. */
        val all = MutableStateFlow<List<PdfDocumentInfo>>(emptyList())

        override fun observeAll(): Flow<List<PdfDocumentInfo>> = all

        override suspend fun get(id: Long): PdfDocumentInfo? = error("Not used by these tests")

        override suspend fun addCreated(
            saved: SavedPdf,
            pageCount: Int,
            isLocked: Boolean,
        ): PdfDocumentInfo = error("Not used by these tests")

        override suspend fun refresh() = error("Not used by these tests")

        override suspend fun rename(
            id: Long,
            name: String,
        ): PdfDocumentInfo? = error("Not used by these tests")

        override suspend fun delete(ids: Collection<Long>) = error("Not used by these tests")
    }

    private class FakePdfFiles : PdfFiles {
        var state: PdfFileState? = null

        override suspend fun stateOf(uri: String): PdfFileState? = state

        override fun keep(uri: String): Boolean = error("Not used by these tests")

        override fun letGo(uri: String) = error("Not used by these tests")

        override suspend fun copy(
            uri: String,
            to: File,
        ) = error("Not used by these tests")
    }

    /**
     * Saves a [copy] and adds it to My PDFs, after [wait] if a test sets it, or fails with
     * [failure].
     */
    private class FakeSaveToMyPdfs(
        private val documents: FakeDocumentRepository,
    ) : SaveToMyPdfs {
        var wait: CompletableDeferred<Unit>? = null
        var failure: Exception? = null
        val saved = mutableListOf<String>()
        val copy = PdfDocumentInfo(
            id = 12,
            uri = "content://media/external_primary/file/12",
            name = "Admission form.pdf",
            sizeBytes = 50_000,
            pageCount = 3,
            createdAt = Instant.parse("2026-12-02T10:00:00Z"),
            isLocked = false,
            isImported = false,
        )

        override suspend fun save(uri: String): PdfDocumentInfo {
            wait?.await()
            failure?.let { throw it }
            saved += uri
            documents.all.value += copy
            return copy
        }
    }

    private class FakeStoragePermission : StoragePermission {
        var missing: String? = null

        override fun missingPermission(): String? = missing
    }

    private class FakeRenderer : PdfRendererService {
        /** The PDF's password, or null if it isn't locked. */
        var password: String? = null
        var failure: Exception? = null
        var waitBeforeOpening = false
        val opened = mutableListOf<Pair<String, String?>>()
        val page = FakeOpenedPdf()

        override suspend fun pageCount(uri: String): Int = error("Not used by these tests")

        override suspend fun renderPage(
            uri: String,
            index: Int,
            widthPx: Int,
        ): Bitmap = error("Not used by these tests")

        override suspend fun open(
            uri: String,
            password: String?,
        ): OpenedPdf {
            opened += uri to password
            if (waitBeforeOpening) kotlinx.coroutines.awaitCancellation()
            failure?.let { throw it }
            val needed = this.password
            if (needed != null &&
                password != needed
            ) {
                throw PdfPasswordException(wasWrong = password != null)
            }
            return page
        }
    }

    private class FakeOpenedPdf : OpenedPdf {
        var renderFailure: Exception? = null
        var isClosed = false

        override val pageCount: Int = 3
        override val pageShapes: List<Float> = List(3) { 1.414f }

        override suspend fun render(
            index: Int,
            widthPx: Int,
        ): Bitmap {
            renderFailure?.let { throw it }
            error("Bitmaps can't be made in JVM tests")
        }

        override suspend fun close() {
            isClosed = true
        }
    }
}
