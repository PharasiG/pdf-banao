package io.github.zav.pdfbanao.core.data

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.data.database.PdfBanaoDatabase
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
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
    private val repository
        get() = RoomDocumentRepository(
            database.documentDao(),
            files,
            folder,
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

    /** Files that are there only if the test says so. */
    private class FakePdfFiles : PdfFiles {
        val states = mutableMapOf<String, PdfFileState>()

        override suspend fun stateOf(uri: String): PdfFileState? = states[uri]
    }
}
