package io.github.zav.pdfbanao.feature.tools.copies

import androidx.lifecycle.SavedStateHandle
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.data.WriteOnCopies
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.tools.MainDispatcherRule
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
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
class WriteOnCopiesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private val writer = FakeWriteOnCopies()
    private val aadhaar = pdf(1)

    private fun TestScope.viewModel(): WriteOnCopiesViewModel {
        repository.documents.value = listOf(aadhaar)
        val viewModel = WriteOnCopiesViewModel(
            documentId = aadhaar.id,
            savedStateHandle = SavedStateHandle(),
            documents = repository,
            writeOnCopies = writer,
            clock = Clock.fixed(Instant.parse("2026-12-02T10:30:00Z"), ZoneOffset.UTC),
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
    fun startsEmptyWithTodaysDateOn() = runTest {
        val state = viewModel().state.value

        assertEquals("", state.text)
        assertTrue(state.addDate)
        assertEquals("02-12-2026", state.today)
        assertFalse(state.canStart)
    }

    @Test
    fun theWordsGetTodaysDateUnlessItIsOff() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(WriteOnCopiesEvent.TextChange("  For SBI KYC only "))
        runCurrent()
        assertEquals("For SBI KYC only · 02-12-2026", viewModel.state.value.words)
        viewModel.onEvent(WriteOnCopiesEvent.AddDateChange(false))
        runCurrent()

        assertEquals("For SBI KYC only", viewModel.state.value.words)
        assertTrue(viewModel.state.value.canStart)
    }

    @Test
    fun veryLongWordsAreCut() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(WriteOnCopiesEvent.TextChange("x".repeat(100)))
        runCurrent()

        assertEquals(60, viewModel.state.value.text.length)
    }

    @Test
    fun startWritesTheWordsOnANewPdf() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(WriteOnCopiesEvent.TextChange("केवल SBI KYC के लिए"))
        runCurrent()

        viewModel.onEvent(WriteOnCopiesEvent.StartClick)
        runCurrent()

        assertEquals(aadhaar to "केवल SBI KYC के लिए · 02-12-2026", writer.asked)
        assertEquals(listOf(writer.made), viewModel.job.value.savedPdfs)
    }

    @Test
    fun blankWordsDoNothing() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(WriteOnCopiesEvent.TextChange("   "))
        runCurrent()

        viewModel.onEvent(WriteOnCopiesEvent.StartClick)
        runCurrent()

        assertNull(writer.asked)
    }

    private fun pdf(id: Long) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = "Aadhaar.pdf",
        sizeBytes = 900_000,
        pageCount = 2,
        createdAt = Instant.parse("2026-12-02T10:00:00Z"),
        isLocked = false,
    )

    private inner class FakeWriteOnCopies : WriteOnCopies {
        var asked: Pair<PdfDocumentInfo, String>? = null
        val made = pdf(20)

        override suspend fun write(
            document: PdfDocumentInfo,
            text: String,
            onProgress: (JobProgress) -> Unit,
        ): PdfDocumentInfo {
            asked = document to text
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
