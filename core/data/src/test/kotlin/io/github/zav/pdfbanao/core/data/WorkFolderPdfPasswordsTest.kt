package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PdfLocker
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import java.io.File
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Lock with password and Remove password (PRD F15), with the real [WorkFolderNewPdfSaver]. */
class WorkFolderPdfPasswordsTest {
    @get:Rule
    val cacheDir = TemporaryFolder()

    private val locker = FakeLocker()
    private val pdfFolder = FakePdfFolder()
    private val documents = FakeDocumentRepository()
    private val clock = Clock.fixed(Instant.parse("2026-11-15T10:30:00Z"), ZoneOffset.UTC)

    private val pdfPasswords: PdfPasswords by lazy {
        WorkFolderPdfPasswords(
            WorkFolderNewPdfSaver(FileStore(cacheDir.root), pdfFolder, documents),
            locker,
            clock,
        )
    }

    private val bills = pdf("Bills.pdf", isLocked = false)
    private val statement = pdf("Statement.pdf", isLocked = true)

    private fun workFolders(): List<File> =
        File(cacheDir.root, "work").listFiles().orEmpty().toList()

    @Test
    fun lockMakesALockedCopyNamedAfterThePdf() = runTest {
        val locked = pdfPasswords.lock(bills, "test123")

        assertEquals(bills.uri, locker.uri)
        assertEquals("test123", locker.password)
        assertEquals("Bills_locked", pdfFolder.savedName)
        assertEquals(FakeLocker.LOCKED, pdfFolder.savedContent)
        assertEquals("Bills_locked.pdf", locked.name)
    }

    @Test
    fun aLockedCopyIsMarkedLockedInMyPdfsWithItsPages() = runTest {
        val locked = pdfPasswords.lock(bills, "test123")

        assertEquals(
            listOf(Added("Bills_locked.pdf", pageCount = 3, isLocked = true)),
            documents.added,
        )
        assertTrue(locked.isLocked)
        assertEquals(3, locked.pageCount)
    }

    @Test
    fun unlockMakesACopyWithoutThePasswordNamedAfterThePdf() = runTest {
        val unlocked = pdfPasswords.unlock(statement, "test123")

        assertEquals(statement.uri, locker.uri)
        assertEquals("test123", locker.password)
        assertEquals("Statement_unlocked", pdfFolder.savedName)
        assertEquals(FakeLocker.UNLOCKED, pdfFolder.savedContent)
        assertEquals(
            listOf(Added("Statement_unlocked.pdf", pageCount = 3, isLocked = false)),
            documents.added,
        )
        assertFalse(unlocked.isLocked)
    }

    @Test
    fun aPdfUnlockedByTheAppIsLockedAgainWithoutBothEndings() = runTest {
        pdfPasswords.lock(pdf("Bills_unlocked.pdf", isLocked = false), "test123")

        assertEquals("Bills_locked", pdfFolder.savedName)
    }

    @Test
    fun aPdfLockedByTheAppIsUnlockedWithoutBothEndings() = runTest {
        pdfPasswords.unlock(pdf("Bills_LOCKED.pdf", isLocked = true), "test123")

        assertEquals("Bills_unlocked", pdfFolder.savedName)
    }

    @Test
    fun aNameThatIsOnlyTheEndingKeepsIt() = runTest {
        pdfPasswords.unlock(pdf("_locked.pdf", isLocked = true), "test123")

        assertEquals("_locked_unlocked", pdfFolder.savedName)
    }

    @Test
    fun aPdfWithoutAUsableNameGetsADatedName() = runTest {
        pdfPasswords.lock(pdf("???.pdf", isLocked = false), "test123")

        assertEquals(PdfNames.defaultName(LocalDateTime.now(clock)), pdfFolder.savedName)
    }

    @Test
    fun theCopyIsMadeInAWorkFolderThatIsDeletedAfterwards() = runTest {
        pdfPasswords.lock(bills, "test123")

        assertTrue(locker.workFolderExisted)
        assertTrue(workFolders().isEmpty())
    }

    @Test
    fun anEmptyPasswordIsAProblemAndNothingIsSaved() = runTest {
        val error = runCatching { pdfPasswords.lock(bills, "") }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertNull(locker.uri)
        assertNull(pdfFolder.savedName)
    }

    @Test
    fun aWrongPasswordSavesNothingAndLeavesNothingBehind() = runTest {
        locker.failure = PdfPasswordException(wasWrong = true)

        val error = runCatching { pdfPasswords.unlock(statement, "wrong") }.exceptionOrNull()

        assertTrue(error is PdfPasswordException)
        assertNull(pdfFolder.savedName)
        assertTrue(documents.added.isEmpty())
        assertTrue(workFolders().isEmpty())
    }

    private fun pdf(
        name: String,
        isLocked: Boolean,
    ) = PdfDocumentInfo(
        id = 1,
        uri = "content://media/external_primary/file/1",
        name = name,
        sizeBytes = 100_000,
        pageCount = if (isLocked) 0 else 3,
        createdAt = Instant.parse("2026-11-15T10:00:00Z"),
        isLocked = isLocked,
    )

    private data class Added(
        val fileName: String,
        val pageCount: Int,
        val isLocked: Boolean,
    )

    /** Remembers what it was asked and writes a few bytes; the PDF has 3 pages. */
    private class FakeLocker : PdfLocker {
        var uri: String? = null
        var password: String? = null
        var workFolderExisted = false
        var failure: Exception? = null

        override suspend fun lock(
            uri: String,
            password: String,
            output: OutputStream,
            workFolder: File,
        ): Int = write(uri, password, output, workFolder, LOCKED)

        override suspend fun unlock(
            uri: String,
            password: String,
            output: OutputStream,
            workFolder: File,
        ): Int = write(uri, password, output, workFolder, UNLOCKED)

        private fun write(
            uri: String,
            password: String,
            output: OutputStream,
            workFolder: File,
            content: String,
        ): Int {
            this.uri = uri
            this.password = password
            workFolderExisted = workFolder.isDirectory
            failure?.let { throw it }
            output.write(content.toByteArray())
            return PAGES
        }

        companion object {
            const val LOCKED = "%PDF-locked"
            const val UNLOCKED = "%PDF-unlocked"
            const val PAGES = 3
        }
    }

    /** Remembers the PDF it was given instead of saving it. */
    private class FakePdfFolder : PdfFolder {
        var savedName: String? = null
        var savedContent: String? = null

        override suspend fun save(
            file: File,
            name: String,
        ): SavedPdf {
            savedName = name
            savedContent = file.readText()
            return SavedPdf(
                uri = "content://media/external_primary/file/9",
                fileName = "$name.pdf",
                sizeBytes = 11,
            )
        }

        override suspend fun rename(
            uri: String,
            name: String,
        ): SavedPdf = error("Not used by these tests")

        override suspend fun delete(uri: String) = error("Not used by these tests")
    }

    private class FakeDocumentRepository : DocumentRepository {
        val added = mutableListOf<Added>()

        override fun observeAll(): Flow<List<PdfDocumentInfo>> = emptyFlow()

        override suspend fun get(id: Long): PdfDocumentInfo? = null

        override suspend fun addCreated(
            saved: SavedPdf,
            pageCount: Int,
            isLocked: Boolean,
        ): PdfDocumentInfo {
            added += Added(saved.fileName, pageCount, isLocked)
            return PdfDocumentInfo(
                id = 9,
                uri = saved.uri,
                name = saved.fileName,
                sizeBytes = saved.sizeBytes,
                pageCount = pageCount,
                createdAt = Instant.EPOCH,
                isLocked = isLocked,
            )
        }

        override suspend fun addOpened(uri: String): PdfDocumentInfo? =
            error("Not used by these tests")

        override suspend fun refresh() = Unit

        override suspend fun rename(
            id: Long,
            name: String,
        ): PdfDocumentInfo? = null

        override suspend fun delete(ids: Collection<Long>) = Unit
    }
}
