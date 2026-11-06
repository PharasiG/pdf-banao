package io.github.zav.pdfbanao.core.data

import android.content.Context
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * "Save as" copies through Android's ContentResolver, the same way it writes to the place picked on
 * the "save to" screen. Here both ends are files in the test's cache folder (`file://` addresses).
 * Picking a real place is checked by hand.
 */
@RunWith(AndroidJUnit4::class)
class ContentResolverSaveAsTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val saveAs by lazy { ContentResolverSaveAs(context) }

    private fun file(name: String) = File(context.cacheDir, name).apply { delete() }

    @Test
    fun copiesTheWholePdf() = runTest {
        val from = file("from.pdf").apply { writeText("%PDF-the whole file") }
        val to = file("to.pdf").apply { createNewFile() }

        saveAs.copy(from.toUri().toString(), to.toUri().toString())

        assertEquals("%PDF-the whole file", to.readText())
    }

    @Test
    fun aMissingPdfIsAProblem() = runTest {
        val to = file("to.pdf").apply { createNewFile() }

        val result = runCatching {
            saveAs.copy(file("gone.pdf").toUri().toString(), to.toUri().toString())
        }

        assertTrue(result.exceptionOrNull() is FileNotFoundException)
    }
}
