package io.github.zav.pdfbanao.core.data

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.data.database.PdfBanaoDatabase
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
    private val repository
        get() = RoomDocumentRepository(
            database.documentDao(),
            files,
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

    /** Files that are there only if the test says so. */
    private class FakePdfFiles : PdfFiles {
        val states = mutableMapOf<String, PdfFileState>()

        override suspend fun stateOf(uri: String): PdfFileState? = states[uri]
    }
}
