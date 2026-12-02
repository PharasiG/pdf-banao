package io.github.zav.pdfbanao.core.data

import android.graphics.Bitmap
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.data.database.PdfBanaoDatabase
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.OpenedPdf
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import io.github.zav.pdfbanao.core.pdf.PdfRendererService
import io.github.zav.pdfbanao.core.pdf.UnreadablePdfException
import java.io.File
import java.io.FileNotFoundException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The My PDFs list, in a real database that only lives in memory. */
@RunWith(AndroidJUnit4::class)
class RoomDocumentRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder<PdfBanaoDatabase>(
        InstrumentationRegistry.getInstrumentation().targetContext,
    ).setDriver(AndroidSQLiteDriver()).build()

    private var now = Instant.parse("2026-10-16T09:00:00Z")
    private val files = FakePdfFiles()
    private val folder = FakePdfFolder()
    private val renderer = FakePdfRendererService()
    private val storagePermission = FakeStoragePermission()
    private val repository
        get() = RoomDocumentRepository(
            database.documentDao(),
            files,
            folder,
            renderer,
            storagePermission,
            Clock.fixed(now, ZoneOffset.UTC),
        )

    private fun saved(
        fileName: String,
        uri: String = "content://media/external_primary/file/${fileName.hashCode()}",
    ) = SavedPdf(uri = uri, fileName = fileName, sizeBytes = 2_400_000)

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun addedPdfComesBackWithItsDetails() = runTest {
        val added = repository.addCreated(
            saved("Bills.pdf", uri = "content://pdf/1"),
            pageCount = 12,
        )

        val expected = PdfDocumentInfo(
            id = added.id,
            uri = "content://pdf/1",
            name = "Bills.pdf",
            sizeBytes = 2_400_000,
            pageCount = 12,
            createdAt = now,
            isLocked = false,
        )
        assertEquals(expected, added)
        assertEquals(expected, repository.get(added.id))
    }

    @Test
    fun aLockedPdfTheAppMadeIsKeptAsLocked() = runTest {
        val added = repository.addCreated(saved("Bills_locked.pdf"), pageCount = 3, isLocked = true)

        assertTrue(added.isLocked)
        assertEquals(3, added.pageCount)
        assertTrue(checkNotNull(repository.get(added.id)).isLocked)
    }

    @Test
    fun eachPdfGetsItsOwnId() = runTest {
        val first = repository.addCreated(saved("One.pdf"), pageCount = 1)
        val second = repository.addCreated(saved("Two.pdf"), pageCount = 1)

        assertNotEquals(first.id, second.id)
    }

    @Test
    fun unknownIdGivesNothing() = runTest {
        assertNull(repository.get(42))
    }

    @Test
    fun listIsNewestFirst() = runTest {
        repository.addCreated(saved("Old.pdf"), pageCount = 1)
        now = now.plusSeconds(60)
        repository.addCreated(saved("New.pdf"), pageCount = 1)

        val names = repository.observeAll().first().map { it.name }

        assertEquals(listOf("New.pdf", "Old.pdf"), names)
    }

    @Test
    fun theSameFileAddedAgainReplacesItsOldRow() = runTest {
        // A file deleted outside the app, then a new one saved with the same address.
        repository.addCreated(saved("Bills.pdf", uri = "content://pdf/1"), pageCount = 3)
        val again = repository.addCreated(
            saved("Bills.pdf", uri = "content://pdf/1"),
            pageCount = 5,
        )

        val all = repository.observeAll().first()

        assertEquals(listOf(again), all)
    }

    // Making the list match the phone (PRD F9)

    @Test
    fun aFileDeletedOutsideTheAppLeavesTheListQuietly() = runTest {
        val kept = repository.addCreated(saved("Kept.pdf", uri = "content://pdf/1"), pageCount = 1)
        repository.addCreated(saved("Deleted.pdf", uri = "content://pdf/2"), pageCount = 1)
        files.states["content://pdf/1"] = PdfFileState("Kept.pdf", 2_400_000)

        repository.refresh()

        assertEquals(listOf(kept), repository.observeAll().first())
    }

    @Test
    fun withoutTheStoragePermissionTheAppsOwnPdfsStay() = runTest {
        // Android 8 and 9, the permission turned off in Settings: the app can't see its own files
        // in Documents/PDF Banao, but they are still there (decision 030).
        val made = repository.addCreated(saved("Made.pdf", uri = "content://pdf/1"), pageCount = 1)
        files.states[OPENED] = PdfFileState("Ration card.pdf", 310_000)
        repository.addOpened(OPENED)
        files.states.clear()
        storagePermission.missing = "android.permission.WRITE_EXTERNAL_STORAGE"

        repository.refresh()

        // Another app's PDF that is gone still leaves the list.
        assertEquals(listOf(made), repository.observeAll().first())
        storagePermission.missing = null
        repository.refresh()
        assertEquals(emptyList<PdfDocumentInfo>(), repository.observeAll().first())
    }

    @Test
    fun aNameAndSizeChangedOutsideTheAppAreTakenOver() = runTest {
        val added = repository.addCreated(
            saved("Bills.pdf", uri = "content://pdf/1"),
            pageCount = 4,
        )
        files.states["content://pdf/1"] = PdfFileState("Electricity bills.pdf", 1_900_000)

        repository.refresh()

        assertEquals(
            added.copy(name = "Electricity bills.pdf", sizeBytes = 1_900_000),
            repository.get(added.id),
        )
    }

    @Test
    fun anUnchangedFileStaysAsItIs() = runTest {
        val added = repository.addCreated(
            saved("Bills.pdf", uri = "content://pdf/1"),
            pageCount = 4,
        )
        files.states["content://pdf/1"] = PdfFileState("Bills.pdf", 2_400_000)

        repository.refresh()

        assertEquals(added, repository.get(added.id))
    }

    // Change name and delete (PRD F9)

    @Test
    fun aNewNameIsCleanedAndKeptWithTheFilesNewAddress() = runTest {
        val added = repository.addCreated(
            saved("Bills.pdf", uri = "content://pdf/1"),
            pageCount = 4,
        )

        val renamed = repository.rename(added.id, "  Light: bill?.PDF ")

        assertEquals("Light bill", folder.renamedTo)
        val expected = added.copy(uri = "content://pdf/renamed", name = "Light bill.pdf")
        assertEquals(expected, renamed)
        assertEquals(expected, repository.get(added.id))
    }

    @Test
    fun aNameWithNothingLeftIsRefused() = runTest {
        val added = repository.addCreated(saved("Bills.pdf"), pageCount = 1)

        val result = runCatching { repository.rename(added.id, "???") }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertNull(folder.renamedTo)
    }

    @Test
    fun renamingAPdfNotInTheListGivesNothing() = runTest {
        assertNull(repository.rename(42, "Bills"))
    }

    @Test
    fun deleteRemovesTheFilesAndTheirRows() = runTest {
        val one = repository.addCreated(saved("One.pdf", uri = "content://pdf/1"), pageCount = 1)
        val two = repository.addCreated(saved("Two.pdf", uri = "content://pdf/2"), pageCount = 1)
        val kept = repository.addCreated(saved("Kept.pdf", uri = "content://pdf/3"), pageCount = 1)

        repository.delete(listOf(one.id, two.id))

        assertEquals(listOf("content://pdf/1", "content://pdf/2"), folder.deleted)
        assertEquals(listOf(kept), repository.observeAll().first())
    }

    @Test
    fun aFileAlreadyGoneStillLeavesTheList() = runTest {
        val gone = repository.addCreated(saved("Gone.pdf", uri = "content://pdf/1"), pageCount = 1)
        folder.deleteFailure = FileNotFoundException("Already gone")

        repository.delete(listOf(gone.id))

        assertTrue(repository.observeAll().first().isEmpty())
    }

    // PDFs opened from somewhere else (task 3.4)

    @Test
    fun anOpenedPdfIsAddedWithItsNamePagesAndToday() = runTest {
        files.states[OPENED] = PdfFileState("Ration card.pdf", 310_000)
        renderer.pageCount = 2

        val added = repository.addOpened(OPENED)

        val expected = PdfDocumentInfo(
            id = added!!.id,
            uri = OPENED,
            name = "Ration card.pdf",
            sizeBytes = 310_000,
            pageCount = 2,
            createdAt = now,
            isLocked = false,
            isImported = true,
        )
        assertEquals(expected, added)
        assertEquals(listOf(expected), repository.observeAll().first())
        assertEquals(listOf(OPENED), files.kept)
        assertTrue(renderer.closed)
    }

    @Test
    fun aLockedPdfIsAddedWithoutItsPages() = runTest {
        files.states[OPENED] = PdfFileState("Bank statement.pdf", 90_000)
        renderer.openFailure = PdfPasswordException(wasWrong = false)

        val added = repository.addOpened(OPENED)!!

        assertTrue(added.isLocked)
        assertEquals(0, added.pageCount)
    }

    @Test
    fun aPdfAndroidDoesNotLetTheAppKeepIsNotAdded() = runTest {
        files.states[OPENED] = PdfFileState("Ration card.pdf", 310_000)
        files.canKeep = false

        assertNull(repository.addOpened(OPENED))
        assertTrue(repository.observeAll().first().isEmpty())
    }

    @Test
    fun aFileThatIsNotAPdfIsNotAddedOrKept() = runTest {
        files.states[OPENED] = PdfFileState("Photo.pdf", 310_000)
        renderer.openFailure = UnreadablePdfException(IllegalStateException("Not a PDF"))

        val result = runCatching { repository.addOpened(OPENED) }

        assertTrue(result.exceptionOrNull() is UnreadablePdfException)
        assertTrue(files.kept.isEmpty())
        assertTrue(repository.observeAll().first().isEmpty())
    }

    @Test
    fun aFileThatIsGoneIsAProblem() = runTest {
        val result = runCatching { repository.addOpened(OPENED) }

        assertTrue(result.exceptionOrNull() is FileNotFoundException)
    }

    @Test
    fun aPdfOpenedAgainIsNotAddedTwice() = runTest {
        files.states[OPENED] = PdfFileState("Ration card.pdf", 310_000)
        val first = repository.addOpened(OPENED)
        now = now.plusSeconds(60)

        val again = repository.addOpened(OPENED)

        assertEquals(first, again)
        assertEquals(listOf(first), repository.observeAll().first())
    }

    @Test
    fun aPdfTheAppMadeOpenedThroughTheFilesAppIsNotAddedTwice() = runTest {
        val made = repository.addCreated(saved("Bills.pdf", uri = "content://pdf/1"), pageCount = 3)
        // The same file, through the Files app's own address for it.
        files.states[OPENED] = PdfFileState("Bills.pdf", 2_400_000)

        val opened = repository.addOpened(OPENED)

        assertEquals(made, opened)
        assertEquals(listOf(made), repository.observeAll().first())
        assertTrue(files.kept.isEmpty())
    }

    @Test
    fun deletingAnOpenedPdfOnlyTakesItOffTheList() = runTest {
        files.states[OPENED] = PdfFileState("Ration card.pdf", 310_000)
        val opened = repository.addOpened(OPENED)!!
        val made = repository.addCreated(saved("Bills.pdf", uri = "content://pdf/1"), pageCount = 3)

        repository.delete(listOf(opened.id, made.id))

        assertEquals(listOf("content://pdf/1"), folder.deleted)
        assertEquals(listOf(OPENED), files.letGo)
        assertTrue(repository.observeAll().first().isEmpty())
    }

    @Test
    fun anOpenedPdfDoesNotGetANewName() = runTest {
        files.states[OPENED] = PdfFileState("Ration card.pdf", 310_000)
        val opened = repository.addOpened(OPENED)!!

        val result = runCatching { repository.rename(opened.id, "Card") }

        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertNull(folder.renamedTo)
        assertEquals(opened, repository.get(opened.id))
    }

    /** Remembers what it was asked to rename and delete. */
    private class FakePdfFolder : PdfFolder {
        var renamedTo: String? = null
        val deleted = mutableListOf<String>()
        var deleteFailure: Exception? = null

        override suspend fun save(
            file: File,
            name: String,
        ): SavedPdf = error("Not used by these tests")

        override suspend fun rename(
            uri: String,
            name: String,
        ): SavedPdf {
            renamedTo = name
            return SavedPdf(
                uri = "content://pdf/renamed",
                fileName = "$name.pdf",
                sizeBytes = 2_400_000,
            )
        }

        override suspend fun delete(uri: String) {
            deleteFailure?.let { throw it }
            deleted += uri
        }
    }

    /** The storage permission is there unless the test says it is [missing]. */
    private class FakeStoragePermission : StoragePermission {
        var missing: String? = null

        override fun missingPermission(): String? = missing
    }

    /** Files that are there only if the test says so. */
    private class FakePdfFiles : PdfFiles {
        val states = mutableMapOf<String, PdfFileState>()
        var canKeep = true
        val kept = mutableListOf<String>()
        val letGo = mutableListOf<String>()

        override suspend fun stateOf(uri: String): PdfFileState? = states[uri]

        override fun keep(uri: String): Boolean {
            if (canKeep) kept += uri
            return canKeep
        }

        override fun letGo(uri: String) {
            letGo += uri
        }

        override suspend fun copy(
            uri: String,
            to: File,
        ) = error("Not used by these tests")
    }

    /** Opens every PDF with [pageCount] pages, or fails with [openFailure]. */
    private class FakePdfRendererService : PdfRendererService {
        var pageCount = 1
        var openFailure: Exception? = null
        var closed = false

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
            openFailure?.let { throw it }
            val count = pageCount
            return object : OpenedPdf {
                override val pageCount = count
                override val pageShapes = List(count) { A4_SHAPE }

                override suspend fun render(
                    index: Int,
                    widthPx: Int,
                ): Bitmap = error("Not used by these tests")

                override suspend fun close() {
                    closed = true
                }
            }
        }
    }

    private companion object {
        /** A PDF's address in another app, like the Files app. */
        const val OPENED = "content://com.android.externalstorage.documents/document/1"
        const val A4_SHAPE = 1.414f
    }
}
