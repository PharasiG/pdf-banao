package io.github.zav.pdfbanao.feature.tools.sign

import androidx.lifecycle.SavedStateHandle
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.SavedSignature
import io.github.zav.pdfbanao.core.data.SignPdf
import io.github.zav.pdfbanao.core.data.SignatureStore
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PagePlace
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.SignatureStroke
import io.github.zav.pdfbanao.feature.tools.MainDispatcherRule
import java.io.File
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
class SignViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private val signatures = FakeSignatures()
    private val signPdf = FakeSignPdf()
    private val letter = pdf(1, pageCount = 3)

    // 300 × 100: three times as wide as high.
    private val signature = SavedSignature(File("signature.png"), 300, 100, savedAt = 1)

    private fun TestScope.viewModel(): SignViewModel {
        repository.documents.value = listOf(letter)
        val viewModel = SignViewModel(
            documentId = letter.id,
            savedStateHandle = SavedStateHandle(),
            documents = repository,
            signatures = signatures,
            signPdf = signPdf,
            jobRunner = JobRunner(backgroundScope),
            storagePermission = object : StoragePermission {
                override fun missingPermission(): String? = null
            },
        )
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        return viewModel
    }

    @Test
    fun withoutASignatureThePadOpensFirst() = runTest {
        val state = viewModel().state.value

        assertTrue(state.showPad)
        assertNull(state.place)
        assertFalse(state.canStart)
    }

    @Test
    fun aDrawnSignatureIsSavedAndThePadCloses() = runTest {
        val viewModel = viewModel()
        val strokes = listOf(SignatureStroke(listOf(1f, 2f, 3f, 4f)))

        viewModel.onEvent(SignEvent.PadDone(strokes, inkWidth = 8f))
        runCurrent()

        assertEquals(strokes, signatures.saved)
        assertFalse(viewModel.state.value.showPad)
        assertEquals(signature, viewModel.state.value.signature)
    }

    @Test
    fun theSignatureStartsAtTheBottomRightInItsShape() = runTest {
        signatures.signature.value = signature
        val viewModel = viewModel()

        viewModel.onEvent(SignEvent.PageRatioKnown(0.5f))
        runCurrent()

        val place = viewModel.state.value.place!!
        assertEquals(0.33f, place.width, 0.001f)
        // A third of the width, its shape 3 : 1, on a page twice as high as wide.
        assertEquals(0.33f / 3f * 0.5f, place.height, 0.001f)
        assertTrue(place.left > 0.5f)
        assertTrue(place.top > 0.7f)
        assertTrue(viewModel.state.value.canStart)
    }

    @Test
    fun aTapMovesItThereAndItStaysOnThePage() = runTest {
        signatures.signature.value = signature
        val viewModel = viewModel()
        viewModel.onEvent(SignEvent.PageRatioKnown(1f))

        viewModel.onEvent(SignEvent.PlaceAt(0.5f, 0.5f))
        runCurrent()
        assertEquals(0.5f, viewModel.state.value.place!!.let { it.left + it.width / 2 }, 0.001f)
        viewModel.onEvent(SignEvent.PlaceAt(1f, 1f))
        runCurrent()

        val place = viewModel.state.value.place!!
        assertEquals(1f, place.left + place.width, 0.001f)
        assertEquals(1f, place.top + place.height, 0.001f)
    }

    @Test
    fun biggerSmallerAndDragging() = runTest {
        signatures.signature.value = signature
        val viewModel = viewModel()
        viewModel.onEvent(SignEvent.PageRatioKnown(1f))

        viewModel.onEvent(SignEvent.BiggerClick)
        viewModel.onEvent(SignEvent.PlaceAt(0.5f, 0.5f))
        viewModel.onEvent(SignEvent.MoveBy(0.1f, -0.1f))
        runCurrent()

        val position = viewModel.state.value.position
        assertEquals(0.33f * 1.25f, position.width, 0.001f)
        assertEquals(0.6f, position.centerX, 0.001f)
        assertEquals(0.4f, position.centerY, 0.001f)
        repeat(20) { viewModel.onEvent(SignEvent.SmallerClick) }
        runCurrent()
        assertEquals(0.08f, viewModel.state.value.position.width, 0.001f)
    }

    @Test
    fun thePageArrowsStayInsideThePdf() = runTest {
        signatures.signature.value = signature
        val viewModel = viewModel()

        viewModel.onEvent(SignEvent.PreviousPageClick)
        viewModel.onEvent(SignEvent.NextPageClick)
        viewModel.onEvent(SignEvent.NextPageClick)
        viewModel.onEvent(SignEvent.NextPageClick)
        runCurrent()

        assertEquals(2, viewModel.state.value.position.pageIndex)
    }

    @Test
    fun startSignsTheShownPageAtThePlaceAndOpensDone() = runTest {
        signatures.signature.value = signature
        val viewModel = viewModel()
        viewModel.onEvent(SignEvent.NextPageClick)
        viewModel.onEvent(SignEvent.PageRatioKnown(0.707f))
        runCurrent()
        val place = viewModel.state.value.place

        viewModel.onEvent(SignEvent.StartClick)
        runCurrent()

        assertEquals(Triple(letter, 1, place), signPdf.asked)
        assertEquals(listOf(signPdf.made), viewModel.job.value.savedPdfs)
    }

    private fun pdf(
        id: Long,
        pageCount: Int,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = "Offer letter.pdf",
        sizeBytes = 900_000,
        pageCount = pageCount,
        createdAt = Instant.parse("2026-12-02T10:00:00Z"),
        isLocked = false,
    )

    private inner class FakeSignatures : SignatureStore {
        override val signature = MutableStateFlow<SavedSignature?>(null)
        var saved: List<SignatureStroke>? = null

        override suspend fun save(
            strokes: List<SignatureStroke>,
            inkWidth: Float,
        ) {
            saved = strokes
            signature.value = this@SignViewModelTest.signature
        }

        override suspend fun delete() {
            signature.value = null
        }
    }

    private inner class FakeSignPdf : SignPdf {
        var asked: Triple<PdfDocumentInfo, Int, PagePlace?>? = null
        val made = pdf(20, pageCount = 3)

        override suspend fun sign(
            document: PdfDocumentInfo,
            pageIndex: Int,
            place: PagePlace,
            onProgress: (JobProgress) -> Unit,
        ): PdfDocumentInfo {
            asked = Triple(document, pageIndex, place)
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
