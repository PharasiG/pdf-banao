package io.github.zav.pdfbanao.core.data

import android.content.Context
import android.os.Build
import android.os.Environment
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Android 8 and 9 way of saving, run on a newer phone: since Android 11, an app may write its
 * own files straight into `Documents`, like Android 8 and 9 allow with the storage permission.
 * The real Android 8 and 9 check is done by hand on such a phone (docs/decisions/007).
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.R)
class LegacyPdfFolderTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Suppress("DEPRECATION")
    private val folderPath = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
        "PDF Banao",
    )
    private val folder by lazy {
        LegacyPdfFolder(context, folderPath, fileProviderAuthority(context))
    }

    // A new name for every test, so files from earlier runs never get in the way.
    private val name = "Test ${UUID.randomUUID()}"

    private fun pdfFile(content: String = "%PDF-test"): File =
        File.createTempFile("made", ".pdf", context.cacheDir).apply { writeText(content) }

    private fun filesNamedLike(prefix: String): List<String> =
        folderPath.list().orEmpty().filter { it.contains(prefix) }.sorted()

    @After
    fun deleteSavedFiles() {
        folderPath.listFiles().orEmpty().filter { name in it.name }.forEach { it.delete() }
    }

    @Test
    fun renameMovesTheFileAndGivesItsNewAddress() = runTest {
        val pdf = folder.save(pdfFile("%PDF-renamed"), name)

        val renamed = folder.rename(pdf.uri, "$name new")

        assertEquals("$name new.pdf", renamed.fileName)
        assertEquals(listOf("$name new.pdf"), filesNamedLike(name))
        val content = context.contentResolver.openInputStream(renamed.uri.toUri())!!.use {
            it.readBytes()
        }
        assertEquals("%PDF-renamed", content.decodeToString())
    }

    @Test
    fun renameToATakenNameGetsTheNextNumber() = runTest {
        folder.save(pdfFile(), name)
        val other = folder.save(pdfFile(), "$name other")

        val renamed = folder.rename(other.uri, name)

        assertEquals("$name (1).pdf", renamed.fileName)
    }

    @Test
    fun deleteRemovesTheFileAndDeletingAgainIsFine() = runTest {
        val pdf = folder.save(pdfFile(), name)

        folder.delete(pdf.uri)
        folder.delete(pdf.uri)

        assertEquals(emptyList<String>(), filesNamedLike(name))
    }

    @Test
    fun savesTheWholePdfAndGivesAnAddressOtherAppsCanOpen() = runTest {
        val result = folder.save(pdfFile("%PDF-whole file"), name)

        assertEquals("$name.pdf", result.fileName)
        assertEquals("%PDF-whole file".length.toLong(), result.sizeBytes)
        assertEquals("%PDF-whole file", File(folderPath, "$name.pdf").readText())
        assertTrue(result.uri.startsWith("content://${context.packageName}.files/"))
        val content = context.contentResolver.openInputStream(result.uri.toUri())!!
            .use { it.readBytes() }
        assertEquals("%PDF-whole file", content.decodeToString())
    }

    @Test
    fun leavesNoUnfinishedFile() = runTest {
        folder.save(pdfFile(), name)

        assertEquals(listOf("$name.pdf"), filesNamedLike(name))
    }

    @Test
    fun aTakenNameGetsTheNextNumber() = runTest {
        val first = folder.save(pdfFile(), name)
        val second = folder.save(pdfFile(), name)

        assertEquals("$name.pdf", first.fileName)
        assertEquals("$name (1).pdf", second.fileName)
    }

    @Test
    fun failureLeavesNothingBehind() = runTest {
        val missing = File(context.cacheDir, "not-there.pdf")

        val result = runCatching { folder.save(missing, name) }

        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(emptyList<String>(), filesNamedLike(name))
        assertFalse(File(folderPath, "$name.pdf").exists())
    }
}
