package io.github.zav.pdfbanao.core.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * "PDF to photos" saves real photos into the phone's `Pictures/PDF Banao/<name>/` folder through
 * MediaStore, then the test deletes them. Android 11 and newer, for the "pending" queries.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.R)
class MediaStorePhotoFolderTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver: ContentResolver
        get() = context.contentResolver

    private var clock = 1_800_000_000_000L
    private val folder by lazy { MediaStorePhotoFolder(resolver) { clock } }

    // A new name for every test, so photos from earlier runs never get in the way.
    private val name = "Test ${UUID.randomUUID()}"

    @Suppress("DEPRECATION")
    private val root = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
        "PDF Banao",
    )

    @After
    fun deleteSavedPhotos() {
        rowsIn(name, alsoNumbered = true).forEach { resolver.delete(it.uri.toUri(), null, null) }
        // MediaStore leaves the emptied folders.
        root.listFiles().orEmpty().filter { name in it.name }.forEach { it.delete() }
    }

    @Test
    fun saveIntoKeepsUsingOneFolderAndNumbersTheSameName() = runTest {
        // Make photo smaller (task 5b.6): every photo in one album.
        val first = folder.saveInto(name, jpeg(Color.RED), "Photo_02-Dec-2026_09-05")
        val second = folder.saveInto(name, jpeg(Color.BLUE), "Photo_02-Dec-2026_09-05")

        assertEquals(name, first.folderName)
        assertEquals(name, second.folderName)
        val rows = rowsIn(name)
        assertEquals(
            listOf("Photo_02-Dec-2026_09-05 (1).jpg", "Photo_02-Dec-2026_09-05.jpg"),
            rows.map { it.name }.sorted(),
        )
        assertTrue(rows.all { it.isPending == 0 && it.mimeType == "image/jpeg" })
        assertEquals(
            listOf(first.uris.single(), second.uris.single()).toSet(),
            rows.map {
                it.uri
            }.toSet(),
        )
    }

    @Test
    fun allPhotosShowUpTogetherInTheirOwnFolder() = runTest {
        val red = jpeg(Color.RED)
        val blue = jpeg(Color.BLUE)
        var whileMaking = emptyList<Row>()

        val saved = folder.saveAll(name) { keeper ->
            keeper.keep(red, "Bills_page_1")
            keeper.keep(blue, "Bills_page_2")
            whileMaking = rowsIn(name)
        }

        // While they were made, they were hidden ("pending").
        assertEquals(listOf(1, 1), whileMaking.map { it.isPending })
        assertEquals(name, saved.folderName)
        val rows = rowsIn(name)
        assertEquals(listOf("Bills_page_1.jpg", "Bills_page_2.jpg"), rows.map { it.name })
        assertTrue(rows.all { it.relativePath == "Pictures/PDF Banao/$name/" })
        assertTrue(rows.all { it.mimeType == "image/jpeg" && it.isPending == 0 })
        val contents = saved.uris.map { uri ->
            resolver.openInputStream(uri.toUri())!!.use { it.readBytes() }
        }
        assertArrayEquals(red.readBytes(), contents[0])
        assertArrayEquals(blue.readBytes(), contents[1])
    }

    @Test
    fun theFirstPhotoIsTheNewestSoGalleriesShowThePagesInOrder() = runTest {
        val saved = folder.saveAll(name) { keeper ->
            repeat(3) { keeper.keep(jpeg(Color.GRAY), "Bills_page_${it + 1}") }
        }

        val taken = saved.uris.map(::dateTakenOf)
        assertEquals(listOf(clock, clock - 1_000, clock - 2_000), taken)
    }

    @Test
    fun theSameNameAgainGetsANewFolder() = runTest {
        val first = folder.saveAll(name) { it.keep(jpeg(Color.RED), "Bills_page_1") }
        val second = folder.saveAll(name) { it.keep(jpeg(Color.RED), "Bills_page_1") }

        assertEquals(name, first.folderName)
        assertEquals("$name (1)", second.folderName)
        assertEquals(listOf("Bills_page_1.jpg"), rowsIn("$name (1)").map { it.name })
    }

    @Test
    fun aProblemLeavesNoPhoto() {
        assertThrows(IOException::class.java) {
            runBlocking {
                folder.saveAll(name) { keeper ->
                    keeper.keep(jpeg(Color.RED), "Bills_page_1")
                    throw IOException("write failed")
                }
            }
        }

        assertEquals(emptyList<Row>(), rowsIn(name))
        // Not even an empty folder is left.
        assertFalse(File(root, name).exists())
    }

    @Test
    fun cancelLeavesNoPhoto() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                folder.saveAll(name) { keeper ->
                    keeper.keep(jpeg(Color.RED), "Bills_page_1")
                    keeper.keep(jpeg(Color.RED), "Bills_page_2")
                    throw CancellationException("Cancel")
                }
            }
        }

        assertEquals(emptyList<Row>(), rowsIn(name))
    }

    /** A small real JPEG of one [color]. */
    private fun jpeg(color: Int): File {
        val bitmap = createBitmap(40, 60).apply { eraseColor(color) }
        return File.createTempFile("photo", ".jpg", context.cacheDir).apply {
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bitmap.recycle()
        }
    }

    private data class Row(
        val uri: String,
        val name: String,
        val relativePath: String,
        val mimeType: String,
        val isPending: Int,
    )

    /**
     * The photos in `Pictures/PDF Banao/[folderName]/` (and "[folderName] (1)" … with
     * [alsoNumbered]), including hidden unfinished ones, by name.
     */
    private fun rowsIn(
        folderName: String,
        alsoNumbered: Boolean = false,
    ): List<Row> {
        val path = "Pictures/PDF Banao/$folderName"
        val query = Bundle().apply {
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            )
            val pattern = if (alsoNumbered) "$path%" else "$path/"
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(pattern))
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
            putString(
                ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                MediaStore.MediaColumns.DISPLAY_NAME,
            )
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val columns = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.IS_PENDING,
        )
        return resolver.query(collection, columns, query, null)!!.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Row(
                            uri = "$collection/${cursor.getLong(0)}",
                            name = cursor.getString(1),
                            relativePath = cursor.getString(2),
                            mimeType = cursor.getString(3),
                            isPending = cursor.getInt(4),
                        ),
                    )
                }
            }
        }
    }

    private fun dateTakenOf(uri: String): Long = resolver.query(
        uri.toUri(),
        arrayOf(MediaStore.MediaColumns.DATE_TAKEN),
        null,
        null,
        null,
    )!!.use { cursor ->
        assertTrue(cursor.moveToFirst())
        cursor.getLong(0)
    }
}
