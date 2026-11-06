package io.github.zav.pdfbanao

import android.content.ClipData
import android.content.Intent
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Reading the photos other apps share with PDF Banao (PRD F7). */
@RunWith(AndroidJUnit4::class)
class SharedPhotosTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val photo1 = "content://com.whatsapp.provider.media/item/1"
    private val photo2 = "content://media/external/images/media/2"
    private val photo3 = "content://media/external/images/media/3"

    private fun shareOne(
        photo: String,
        type: String = "image/jpeg",
    ) = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, photo.toUri())

    private fun shareMany(vararg photos: String) = Intent(Intent.ACTION_SEND_MULTIPLE)
        .setType("image/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(photos.map(String::toUri)))

    @Test
    fun onePhoto() {
        assertEquals(listOf(photo1), sharedPhotos(shareOne(photo1), context))
    }

    @Test
    fun manyPhotosInTheOrderTheyWereSharedAndEachOnce() {
        val intent = shareMany(photo2, photo1, photo3, photo1)

        assertEquals(listOf(photo2, photo1, photo3), sharedPhotos(intent, context))
    }

    @Test
    fun photosOnlyInTheClipData() {
        val clip = ClipData.newRawUri(null, photo1.toUri()).apply {
            addItem(ClipData.Item(photo2.toUri()))
        }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/png").apply {
            clipData = clip
        }

        assertEquals(listOf(photo1, photo2), sharedPhotos(intent, context))
    }

    @Test
    fun notAShareOfPhotos() {
        assertNull(sharedPhotos(shareOne(photo1, type = "text/plain"), context))
        assertNull(sharedPhotos(shareOne(photo1, type = "application/pdf"), context))
        assertNull(sharedPhotos(Intent(Intent.ACTION_MAIN), context))
        assertNull(
            sharedPhotos(
                Intent(Intent.ACTION_VIEW).setDataAndType(photo1.toUri(), "image/jpeg"),
                context,
            ),
        )
        assertNull(sharedPhotos(Intent(Intent.ACTION_SEND).setType("image/jpeg"), context))
    }

    @Test
    fun fileAddressesAndTheAppsOwnFilesAreLeftOut() {
        val ownFile = "content://${context.packageName}.files/work/page.jpg"
        val privateFile = "file:///data/data/${context.packageName}/databases/documents.db"

        assertEquals(
            listOf(photo2),
            sharedPhotos(shareMany(ownFile, photo2, privateFile), context),
        )
        assertNull(sharedPhotos(shareMany(ownFile, privateFile), context))
    }

    @Test
    fun openedAgainFromTheRecentApps() {
        val intent = shareOne(photo1).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)

        assertNull(sharedPhotos(intent, context))
    }

    @Test
    fun anImageTypeLikeWebpOrHeic() {
        assertEquals(listOf(photo1), sharedPhotos(shareOne(photo1, "image/heic"), context))
        assertEquals(listOf(photo2), sharedPhotos(shareOne(photo2, "image/webp"), context))
    }
}
