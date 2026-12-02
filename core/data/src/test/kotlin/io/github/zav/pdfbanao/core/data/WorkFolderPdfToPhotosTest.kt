package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PhotoQuality
import io.github.zav.pdfbanao.core.pdf.PdfPhotoMaker
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkFolderPdfToPhotosTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val fileStore by lazy { FileStore(folder.newFolder("cache")) }
    private val photoMaker = FakePhotoMaker()
    private val photoFolder = FakePhotoFolder()
    private val clock = Clock.fixed(Instant.parse("2026-11-15T10:30:00Z"), ZoneOffset.UTC)
    private val pdfToPhotos by lazy {
        WorkFolderPdfToPhotos(fileStore, photoFolder, photoMaker, clock)
    }

    private val bills = PdfDocumentInfo(
        id = 1,
        uri = "content://media/external_primary/file/1",
        name = "Bills.pdf",
        sizeBytes = 900_000,
        pageCount = 5,
        createdAt = Instant.parse("2026-11-15T10:00:00Z"),
        isLocked = false,
    )

    @Test
    fun eachPageBecomesAPhotoNamedAfterThePdfInAFolderNamedAfterIt() = runTest {
        val saved = pdfToPhotos.makePhotos(bills, listOf(0, 2, 4), PhotoQuality.High) {}

        assertEquals(bills.uri, photoMaker.uri)
        assertEquals(listOf(0, 2, 4), photoMaker.pages)
        assertEquals(PhotoQuality.High, photoMaker.quality)
        assertEquals("Bills", photoFolder.folderName)
        assertEquals(listOf("Bills_page_1", "Bills_page_3", "Bills_page_5"), photoFolder.names)
        assertEquals(
            listOf("JPEG of page 1", "JPEG of page 3", "JPEG of page 5"),
            photoFolder.texts,
        )
        assertEquals("Bills", saved.folderName)
        assertEquals(
            listOf(
                PagePhoto("content://photos/Bills_page_1.jpg", 0),
                PagePhoto("content://photos/Bills_page_3.jpg", 2),
                PagePhoto("content://photos/Bills_page_5.jpg", 4),
            ),
            saved.photos,
        )
    }

    @Test
    fun aNameWithNothingUsableGetsADatedOne() = runTest {
        pdfToPhotos.makePhotos(bills.copy(name = "???.pdf"), listOf(0), PhotoQuality.Normal) {}

        assertEquals("PDF_Banao_15-Nov-2026_10-30", photoFolder.folderName)
        assertEquals(listOf("PDF_Banao_15-Nov-2026_10-30_page_1"), photoFolder.names)
    }

    @Test
    fun theProgressComesFromThePhotoMaker() = runTest {
        val progress = mutableListOf<JobProgress>()

        pdfToPhotos.makePhotos(bills, listOf(1, 3), PhotoQuality.Normal) { progress += it }

        assertEquals(listOf(JobProgress(1, 2), JobProgress(2, 2)), progress)
    }

    @Test
    fun theWorkFolderIsDeletedWhenDone() = runTest {
        pdfToPhotos.makePhotos(bills, listOf(0), PhotoQuality.Normal) {}

        assertTrue(photoMaker.workFolder?.exists() == false)
    }

    @Test
    fun aProblemLeavesNoPhotosAndNoWorkFolder() {
        photoMaker.failAfter = 1

        assertThrows(IOException::class.java) {
            runBlocking { pdfToPhotos.makePhotos(bills, listOf(0, 1, 2), PhotoQuality.Normal) {} }
        }

        assertTrue(photoFolder.wasThrownAway)
        assertFalse(photoMaker.workFolder!!.exists())
    }

    @Test
    fun cancelLeavesNoPhotosAndNoWorkFolder() {
        photoMaker.cancelAfter = 2

        assertThrows(CancellationException::class.java) {
            runBlocking { pdfToPhotos.makePhotos(bills, listOf(0, 1, 2), PhotoQuality.Normal) {} }
        }

        assertTrue(photoFolder.wasThrownAway)
        assertFalse(photoMaker.workFolder!!.exists())
    }

    @Test
    fun noPagesIsAProblem() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { pdfToPhotos.makePhotos(bills, emptyList(), PhotoQuality.Normal) {} }
        }
    }

    /** Writes a small "JPEG" per page in the work folder, like the real one, and reports each. */
    private class FakePhotoMaker : PdfPhotoMaker {
        var uri: String? = null
        var pages: List<Int> = emptyList()
        var quality: PhotoQuality? = null
        var workFolder: File? = null

        /** Fails with a problem after this many photos. */
        var failAfter: Int? = null

        /** Is cancelled after this many photos. */
        var cancelAfter: Int? = null

        override suspend fun makePhotos(
            uri: String,
            pages: List<Int>,
            quality: PhotoQuality,
            workFolder: File,
            onProgress: (JobProgress) -> Unit,
            onPhoto: suspend (pageIndex: Int, photo: File) -> Unit,
        ) {
            this.uri = uri
            this.pages = pages
            this.quality = quality
            this.workFolder = workFolder
            pages.forEachIndexed { done, pageIndex ->
                if (done == failAfter) throw IOException("write failed")
                if (done == cancelAfter) throw CancellationException("Cancel")
                onProgress(JobProgress(done + 1, pages.size))
                val photo = File(workFolder, "page-${pageIndex + 1}.jpg")
                photo.writeText("JPEG of page ${pageIndex + 1}")
                onPhoto(pageIndex, photo)
                photo.delete()
            }
        }
    }

    /** Keeps what it is given in memory; throws it all away if `make` fails. */
    private class FakePhotoFolder : PhotoFolder {
        override suspend fun saveInto(
            folderName: String,
            photo: File,
            name: String,
        ): SavedPhotos = error("Not used by these tests")

        var folderName: String? = null
        val names = mutableListOf<String>()
        val texts = mutableListOf<String>()
        var wasThrownAway = false

        override suspend fun saveAll(
            folderName: String,
            make: suspend (keeper: PhotoKeeper) -> Unit,
        ): SavedPhotos {
            this.folderName = folderName
            try {
                make { photo, name ->
                    names += name
                    texts += photo.readText()
                }
            } catch (error: Throwable) {
                wasThrownAway = true
                names.clear()
                throw error
            }
            return SavedPhotos(folderName, names.map { "content://photos/$it.jpg" })
        }
    }
}
