package io.github.zav.pdfbanao.core.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Saves real files into the emulator's `Documents/PDF Banao` folder, then deletes them. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
class MediaStorePdfFolderTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver: ContentResolver
        get() = context.contentResolver

    private val folder by lazy { MediaStorePdfFolder(resolver) }

    // A new name for every test, so files from earlier runs never get in the way.
    private val name = "Test ${UUID.randomUUID()}"
    private val saved = mutableListOf<String>()

    private fun pdfFile(content: String = "%PDF-test"): File =
        File.createTempFile("made", ".pdf", context.cacheDir).apply { writeText(content) }

    @After
    fun deleteSavedFiles() {
        saved.forEach { resolver.delete(it.toUri(), null, null) }
    }

    @Test
    fun savesTheWholePdfInDocumentsPdfBanao() = runTest {
        val result = folder.save(pdfFile("%PDF-whole file"), name)
        saved += result.uri

        assertEquals("$name.pdf", result.fileName)
        assertEquals("%PDF-whole file".length.toLong(), result.sizeBytes)
        val row = rowOf(result.uri.toUri())
        assertEquals("$name.pdf", row.name)
        assertEquals("Documents/PDF Banao/", row.relativePath)
        assertEquals("application/pdf", row.mimeType)
        assertEquals("Visible to other apps", 0, row.isPending)
        val content = resolver.openInputStream(result.uri.toUri())!!.use { it.readBytes() }
        assertEquals("%PDF-whole file", content.decodeToString())
    }

    @Test
    fun aTakenNameGetsTheNextNumber() = runTest {
        val first = folder.save(pdfFile(), name).also { saved += it.uri }
        val second = folder.save(pdfFile(), name).also { saved += it.uri }
        val third = folder.save(pdfFile(), name).also { saved += it.uri }

        assertEquals("$name.pdf", first.fileName)
        assertEquals("$name (1).pdf", second.fileName)
        assertEquals("$name (2).pdf", third.fileName)
    }

    @Test
    fun upperAndLowerCaseCountAsTheSameName() = runTest {
        folder.save(pdfFile(), name).also { saved += it.uri }

        val second = folder.save(pdfFile(), name.uppercase()).also { saved += it.uri }

        assertEquals("${name.uppercase()} (1).pdf", second.fileName)
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.R)
    fun failureLeavesNoFileBehind() = runTest {
        val missing = File(context.cacheDir, "not-there.pdf")

        val result = runCatching { folder.save(missing, name) }

        assertTrue(result.exceptionOrNull() is FileNotFoundException)
        assertEquals(emptyList<String>(), filesNamedLike(name))
    }

    @Test
    fun renameGivesTheNewNameAtTheSameAddress() = runTest {
        val pdf = folder.save(pdfFile("%PDF-renamed"), name).also { saved += it.uri }

        val renamed = folder.rename(pdf.uri, "$name new")

        assertEquals(pdf.uri, renamed.uri)
        assertEquals("$name new.pdf", renamed.fileName)
        assertEquals("%PDF-renamed".length.toLong(), renamed.sizeBytes)
        assertEquals("$name new.pdf", rowOf(pdf.uri.toUri()).name)
    }

    @Test
    fun renameToATakenNameGetsTheNextNumber() = runTest {
        folder.save(pdfFile(), name).also { saved += it.uri }
        val other = folder.save(pdfFile(), "$name other").also { saved += it.uri }

        val renamed = folder.rename(other.uri, name)

        assertEquals("$name (1).pdf", renamed.fileName)
    }

    @Test
    fun deleteRemovesTheFileAndDeletingAgainIsFine() = runTest {
        val pdf = folder.save(pdfFile(), name)

        folder.delete(pdf.uri)
        folder.delete(pdf.uri)

        val left = resolver.query(pdf.uri.toUri(), null, null, null, null)?.use { it.count } ?: 0
        assertEquals(0, left)
    }

    private data class Row(
        val name: String,
        val relativePath: String,
        val mimeType: String,
        val isPending: Int,
    )

    private fun rowOf(uri: Uri): Row {
        val columns = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.IS_PENDING,
        )
        return resolver.query(uri, columns, null, null, null)!!.use { cursor ->
            assertTrue("The file should be in MediaStore", cursor.moveToFirst())
            Row(cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getInt(3))
        }
    }

    /** Every file whose name starts with [prefix], including hidden unfinished ones. */
    private fun filesNamedLike(prefix: String): List<String> {
        val query = Bundle().apply {
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
            )
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("$prefix%"))
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        }
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
            query,
            null,
        )!!.use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
    }
}
