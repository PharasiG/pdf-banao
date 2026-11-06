package io.github.zav.pdfbanao.core.data

import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The camera scanner's pictures in the app's cache (decision 012). */
class ScanFilesTest {
    @get:Rule
    val cacheDir = TemporaryFolder()

    private val fileStore by lazy { FileStore(cacheDir.root) }
    private val scanFolder by lazy {
        File(cacheDir.root, "mlkit_docscan_ui_client").apply { mkdirs() }
    }

    private fun scan(name: String) = File(scanFolder, name).apply { writeText("jpeg") }

    @Test
    fun deletesTheScannersPictures() = runTest {
        val page = scan("page1.jpg")

        fileStore.deleteScans(listOf(page.toURI().toString()))

        assertFalse(page.exists())
    }

    @Test
    fun leavesOtherPhotosAlone() = runTest {
        val elsewhere = File(cacheDir.root, "other.jpg").apply { writeText("jpeg") }
        val kept = scan("page1.jpg")

        fileStore.deleteScans(
            listOf(
                elsewhere.toURI().toString(),
                "content://media/picker/0/photo1",
                "file://" + File(scanFolder, "../other.jpg").path,
                "not a uri at all",
            ),
        )

        assertTrue(elsewhere.exists())
        assertTrue(kept.exists())
    }

    @Test
    fun atAppStartOnlyPicturesOlderThanADayAreDeleted() = runTest {
        val now = System.currentTimeMillis()
        val old = scan("old.jpg").apply { setLastModified(now - 25 * HOUR) }
        val recent = scan("recent.jpg").apply { setLastModified(now - 2 * HOUR) }

        fileStore.deleteOldScans(nowMillis = now)

        assertFalse(old.exists())
        assertTrue(recent.exists())
    }

    private companion object {
        const val HOUR = 60 * 60 * 1000L
    }
}
