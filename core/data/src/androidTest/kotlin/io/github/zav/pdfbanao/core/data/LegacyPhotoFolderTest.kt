package io.github.zav.pdfbanao.core.data

import android.content.Context
import android.os.Build
import android.os.Environment
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Android 8 and 9 way of saving photos, on Android 8 and 9 with the storage permission, and on
 * Android 11 and newer, where an app may write its own files straight into `Pictures` too
 * ([allowLegacySaving], like [LegacyPdfFolderTest]).
 */
@RunWith(AndroidJUnit4::class)
class LegacyPhotoFolderTest {
    @Before
    fun canSaveTheOldWay() = allowLegacySaving()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Suppress("DEPRECATION")
    private val root = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
        "PDF Banao",
    )
    private val clock = 1_800_000_000_000L
    private val folder by lazy {
        LegacyPhotoFolder(context, root, fileProviderAuthority(context)) { clock }
    }

    // A new name for every test, so folders from earlier runs never get in the way.
    private val name = "Test ${UUID.randomUUID()}"

    private fun photoFile(content: String): File =
        File.createTempFile("photo", ".jpg", context.cacheDir).apply { writeText(content) }

    @After
    fun deleteSavedFolders() {
        root.listFiles().orEmpty().filter { name in it.name }.forEach { it.deleteRecursively() }
    }

    @Test
    fun thePhotosGetTheirRealNamesOnlyAtTheEnd() = runTest {
        var whileMaking = emptyList<String>()

        val saved = folder.saveAll(name) { keeper ->
            keeper.keep(photoFile("page 1"), "Bills_page_1")
            keeper.keep(photoFile("page 2"), "Bills_page_2")
            whileMaking = File(root, name).list().orEmpty().sorted()
        }

        // Hidden while they were made, so the Gallery skipped them.
        assertEquals(listOf(".Bills_page_1.part.jpg", ".Bills_page_2.part.jpg"), whileMaking)
        assertEquals(name, saved.folderName)
        val files = File(root, name).listFiles().orEmpty().sortedBy { it.name }
        assertEquals(listOf("Bills_page_1.jpg", "Bills_page_2.jpg"), files.map { it.name })
        // Other apps read them through the FileProvider.
        val contents = saved.uris.map { uri ->
            assertTrue(uri, uri.startsWith("content://"))
            context.contentResolver.openInputStream(uri.toUri())!!.use { it.readBytes() }
        }
        assertEquals(listOf("page 1", "page 2"), contents.map { it.decodeToString() })
        // The first page is the newest, so galleries show the pages in order. Android 8 and 9
        // don't let an app change the time of a file in shared storage (decision 030).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            assertTrue(files[0].lastModified() > files[1].lastModified())
        }
    }

    @Test
    fun saveIntoKeepsUsingOneFolderAndNumbersTheSameName() = runTest {
        // Make photo smaller (task 5b.6): every photo in one album.
        folder.saveInto(name, photoFile("first"), "Photo")
        val second = folder.saveInto(name, photoFile("second"), "Photo")

        val inFolder = File(root, name).listFiles().orEmpty().map { it.name }.sorted()
        assertEquals(listOf("Photo (1).jpg", "Photo.jpg"), inFolder)
        assertEquals("second", File(root, "$name/Photo (1).jpg").readText())
        assertEquals(name, second.folderName)
        assertEquals(1, second.uris.size)
    }

    @Test
    fun theSameNameAgainGetsANewFolder() = runTest {
        val first = folder.saveAll(name) { it.keep(photoFile("1"), "Bills_page_1") }
        val second = folder.saveAll(name) { it.keep(photoFile("1"), "Bills_page_1") }

        assertEquals(name, first.folderName)
        assertEquals("$name (1)", second.folderName)
        assertTrue(File(root, "$name (1)/Bills_page_1.jpg").isFile)
    }

    @Test
    fun aProblemLeavesNoPhotoAndNoFolder() {
        assertThrows(IOException::class.java) {
            runBlocking {
                folder.saveAll(name) { keeper ->
                    keeper.keep(photoFile("page 1"), "Bills_page_1")
                    throw IOException("write failed")
                }
            }
        }

        assertFalse(File(root, name).exists())
    }
}
