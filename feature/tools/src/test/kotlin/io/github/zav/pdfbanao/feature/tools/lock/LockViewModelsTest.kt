package io.github.zav.pdfbanao.feature.tools.lock

import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.PdfPasswords
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import io.github.zav.pdfbanao.core.pdf.PdfPasswordNotUsableException
import io.github.zav.pdfbanao.feature.tools.MainDispatcherRule
import java.io.FileNotFoundException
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

/** Lock with password and Remove password (PRD F15): [LockViewModel] and [UnlockViewModel]. */
@OptIn(ExperimentalCoroutinesApi::class)
class LockViewModelsTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private val pdfPasswords = FakePdfPasswords()
    private val noPermissionNeeded = object : StoragePermission {
        override fun missingPermission(): String? = null
    }

    private val bills = pdf(1, "Bills.pdf", isLocked = false)
    private val statement = pdf(2, "Statement.pdf", isLocked = true)

    private fun TestScope.lockViewModel(document: PdfDocumentInfo = bills): LockViewModel {
        repository.documents.value = listOf(document)
        val viewModel = LockViewModel(
            documentId = document.id,
            documents = repository,
            pdfPasswords = pdfPasswords,
            jobRunner = JobRunner(backgroundScope),
            storagePermission = noPermissionNeeded,
        )
        // Watched, as the screen does.
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        return viewModel
    }

    private fun TestScope.unlockViewModel(document: PdfDocumentInfo = statement): UnlockViewModel {
        repository.documents.value = listOf(document)
        val viewModel = UnlockViewModel(
            documentId = document.id,
            documents = repository,
            pdfPasswords = pdfPasswords,
            jobRunner = JobRunner(backgroundScope),
            storagePermission = noPermissionNeeded,
        )
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        return viewModel
    }

    private fun LockViewModel.type(
        password: String,
        again: String,
    ) {
        onEvent(LockEvent.PasswordChange(password))
        onEvent(LockEvent.PasswordAgainChange(again))
    }

    // Lock with password

    @Test
    fun lockShowsThePdfAndWaitsForBothPasswords() = runTest {
        val viewModel = lockViewModel()

        assertEquals(bills, viewModel.state.value.document)
        assertFalse(viewModel.state.value.canStart)
        viewModel.onEvent(LockEvent.PasswordChange("test123"))
        runCurrent()
        assertFalse(viewModel.state.value.canStart)
        viewModel.onEvent(LockEvent.PasswordAgainChange("test123"))
        runCurrent()
        assertTrue(viewModel.state.value.canStart)
    }

    @Test
    fun theSamePasswordTwiceLocksThePdfAndOpensDone() = runTest {
        val viewModel = lockViewModel()
        viewModel.type("test123", "test123")

        viewModel.onEvent(LockEvent.StartClick)
        runCurrent()

        assertEquals(Asked("lock", bills, "test123"), pdfPasswords.asked)
        assertEquals(listOf(pdfPasswords.made), viewModel.job.value.savedPdfs)
    }

    @Test
    fun twoDifferentPasswordsSaySoAndLockNothing() = runTest {
        val viewModel = lockViewModel()
        viewModel.type("test123", "test12")

        viewModel.onEvent(LockEvent.StartClick)
        runCurrent()

        assertTrue(viewModel.state.value.showPasswordsDiffer)
        assertNull(pdfPasswords.asked)
        assertFalse(viewModel.job.value.isWorking)
    }

    @Test
    fun typingAgainTakesTheDifferentPasswordsNoteAway() = runTest {
        val viewModel = lockViewModel()
        viewModel.type("test123", "test12")
        viewModel.onEvent(LockEvent.StartClick)

        viewModel.onEvent(LockEvent.PasswordAgainChange("test123"))
        runCurrent()

        assertFalse(viewModel.state.value.showPasswordsDiffer)
    }

    @Test
    fun aPasswordAPdfCanNotHaveSaysSoUnderTheBox() = runTest {
        val viewModel = lockViewModel()
        pdfPasswords.failure = PdfPasswordNotUsableException(IllegalArgumentException("Prohibited"))
        viewModel.type("پاس word", "پاس word")

        viewModel.onEvent(LockEvent.StartClick)
        runCurrent()

        assertEquals(AppError.PasswordNotUsable, viewModel.job.value.fieldError)
        assertNull(viewModel.job.value.error)
        viewModel.onEvent(LockEvent.PasswordChange("password"))
        assertNull(viewModel.job.value.fieldError)
    }

    @Test
    fun otherProblemsAreANoteAtTheBottom() = runTest {
        val viewModel = lockViewModel()
        pdfPasswords.failure = FileNotFoundException("Gone")
        viewModel.type("test123", "test123")

        viewModel.onEvent(LockEvent.StartClick)
        runCurrent()

        assertEquals(AppError.FileNotFound, viewModel.job.value.error)
        assertNull(viewModel.job.value.fieldError)
    }

    @Test
    fun thePasswordsAreNotInTheStatesText() = runTest {
        val viewModel = lockViewModel()
        viewModel.type("secret-one", "secret-two")
        runCurrent()

        val text = viewModel.state.value.toString() + LockEvent.PasswordChange("secret-one")

        assertFalse(text.contains("secret"))
    }

    @Test
    fun lockGoesBackWhenThePdfIsGone() = runTest {
        val viewModel = lockViewModel()

        repository.documents.value = emptyList()
        runCurrent()

        assertTrue(viewModel.state.value.isGone)
        assertFalse(viewModel.state.value.canStart)
    }

    // Remove password

    @Test
    fun unlockWaitsForThePasswordThenRemovesItAndOpensDone() = runTest {
        val viewModel = unlockViewModel()
        assertEquals(statement, viewModel.state.value.document)
        assertFalse(viewModel.state.value.canStart)

        viewModel.onEvent(UnlockEvent.PasswordChange("test123"))
        runCurrent()
        assertTrue(viewModel.state.value.canStart)
        viewModel.onEvent(UnlockEvent.StartClick)
        runCurrent()

        assertEquals(Asked("unlock", statement, "test123"), pdfPasswords.asked)
        assertEquals(listOf(pdfPasswords.made), viewModel.job.value.savedPdfs)
    }

    @Test
    fun aWrongPasswordSaysSoUnderTheBoxAndCanBeTriedAgain() = runTest {
        val viewModel = unlockViewModel()
        pdfPasswords.failure = PdfPasswordException(wasWrong = true)
        viewModel.onEvent(UnlockEvent.PasswordChange("test12"))

        viewModel.onEvent(UnlockEvent.StartClick)
        runCurrent()

        assertEquals(AppError.WrongPassword, viewModel.job.value.fieldError)
        assertNull(viewModel.job.value.error)
        assertFalse(viewModel.job.value.isWorking)
        // What was typed stays, to check it with "Show".
        assertEquals("test12", viewModel.state.value.password)

        viewModel.onEvent(UnlockEvent.PasswordChange("test123"))
        assertNull(viewModel.job.value.fieldError)
        pdfPasswords.failure = null
        viewModel.onEvent(UnlockEvent.StartClick)
        runCurrent()

        assertEquals(Asked("unlock", statement, "test123"), pdfPasswords.asked)
        assertEquals(listOf(pdfPasswords.made), viewModel.job.value.savedPdfs)
    }

    @Test
    fun withoutAPasswordNothingStarts() = runTest {
        val viewModel = unlockViewModel()

        viewModel.onEvent(UnlockEvent.StartClick)
        runCurrent()

        assertNull(pdfPasswords.asked)
    }

    @Test
    fun thePasswordIsNotInTheUnlockStatesText() = runTest {
        val viewModel = unlockViewModel()
        viewModel.onEvent(UnlockEvent.PasswordChange("secret"))
        runCurrent()

        val text = viewModel.state.value.toString() + UnlockEvent.PasswordChange("secret")

        assertFalse(text.contains("secret"))
    }

    private fun pdf(
        id: Long,
        name: String,
        isLocked: Boolean,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = name,
        sizeBytes = 100_000,
        pageCount = if (isLocked) 0 else 3,
        createdAt = Instant.parse("2026-11-15T10:00:00Z"),
        isLocked = isLocked,
    )

    private data class Asked(
        val what: String,
        val document: PdfDocumentInfo,
        val password: String,
    )

    private inner class FakePdfPasswords : PdfPasswords {
        var asked: Asked? = null
        var failure: Exception? = null
        val made = pdf(20, "Bills_locked.pdf", isLocked = true)

        override suspend fun lock(
            document: PdfDocumentInfo,
            password: String,
        ): PdfDocumentInfo = answer(Asked("lock", document, password))

        override suspend fun unlock(
            document: PdfDocumentInfo,
            password: String,
        ): PdfDocumentInfo = answer(Asked("unlock", document, password))

        private fun answer(asked: Asked): PdfDocumentInfo {
            failure?.let { throw it }
            this.asked = asked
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
