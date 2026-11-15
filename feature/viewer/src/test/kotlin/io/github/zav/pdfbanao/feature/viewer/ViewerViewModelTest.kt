package io.github.zav.pdfbanao.feature.viewer

import android.graphics.Bitmap
import androidx.lifecycle.ViewModelStore
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.PdfFileState
import io.github.zav.pdfbanao.core.data.PdfFiles
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.OpenedPdf
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import io.github.zav.pdfbanao.core.pdf.PdfRendererService
import io.github.zav.pdfbanao.core.pdf.UnreadablePdfException
import java.io.IOException
import java.time.Instant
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
class ViewerViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val renderer = FakeRenderer()
    private val documents = FakeDocumentRepository()
    private val files = FakePdfFiles()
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

        override fun observeAll(): Flow<List<PdfDocumentInfo>> = emptyFlow()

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
