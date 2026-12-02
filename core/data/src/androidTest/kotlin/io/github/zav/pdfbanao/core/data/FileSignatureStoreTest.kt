package io.github.zav.pdfbanao.core.data

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.SignatureStroke
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The signature is kept as a see-through PNG in the app's own folder (decision 038). */
@RunWith(AndroidJUnit4::class)
class FileSignatureStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = FileSignatureStore(context)

    @After
    fun deleteIt() = runTest { store.delete() }

    @Test
    fun aSavedSignatureIsKeptAndShows() = runTest {
        store.save(listOf(SignatureStroke(listOf(10f, 10f, 210f, 60f))), inkWidth = 6f)

        val saved = checkNotNull(store.signature.value)
        assertTrue(saved.file.isFile)
        assertTrue(saved.file.path.startsWith(context.noBackupFilesDir.path))
        // 200 × 50 of ink and a margin of 12 on each side.
        assertEquals(224, saved.widthPx)
        assertEquals(74, saved.heightPx)
        val picture = BitmapFactory.decodeFile(saved.file.path)
        assertTrue("see-through around the ink", picture.hasAlpha())
        picture.recycle()
        // A new store (the app opened again) finds it.
        assertEquals(saved.file, FileSignatureStore(context).signature.value?.file)
    }

    @Test
    fun deletingItLeavesNoSignature() = runTest {
        store.save(listOf(SignatureStroke(listOf(10f, 10f))), inkWidth = 6f)
        val file = store.signature.value!!.file

        store.delete()

        assertNull(store.signature.value)
        assertFalse(file.exists())
    }
}
