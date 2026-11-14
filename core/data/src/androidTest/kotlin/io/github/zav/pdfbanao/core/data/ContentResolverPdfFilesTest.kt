package io.github.zav.pdfbanao.core.data

import android.content.Context
import android.os.Build
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Looks at real files in `Documents/PDF Banao`, made and deleted by the test. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
class ContentResolverPdfFilesTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val files by lazy { ContentResolverPdfFiles(context) }
    private val folder by lazy { MediaStorePdfFolder(context.contentResolver) }
    private val saved = mutableListOf<String>()

    private suspend fun savePdf(content: String): SavedPdf {
        val file = File.createTempFile("made", ".pdf", context.cacheDir).apply {
            writeText(content)
        }
        return folder.save(file, "Test ${UUID.randomUUID()}").also { saved += it.uri }
    }

    @After
    fun deleteSavedFiles() {
        saved.forEach { context.contentResolver.delete(it.toUri(), null, null) }
    }

    @Test
    fun aSavedPdfHasItsNameAndSize() = runTest {
        val pdf = savePdf("%PDF-twelve")

        assertEquals(
            PdfFileState(pdf.fileName, "%PDF-twelve".length.toLong()),
            files.stateOf(pdf.uri),
        )
    }

    @Test
    fun aDeletedPdfIsGone() = runTest {
        val pdf = savePdf("%PDF-gone")
        context.contentResolver.delete(pdf.uri.toUri(), null, null)

        assertNull(files.stateOf(pdf.uri))
    }

    @Test
    fun anAddressNoAppKnowsIsGone() = runTest {
        assertNull(files.stateOf("content://no.such.app/file/1"))
    }

    @Test
    fun aFileNoAppAllowedToKeepIsNotKeptAndLettingGoIsFine() = runTest {
        // Only Android's "open" screen (or an app that allows it) gives a permission to keep.
        val pdf = savePdf("%PDF-not-kept")

        assertFalse(files.keep(pdf.uri))
        files.letGo(pdf.uri)
    }
}
