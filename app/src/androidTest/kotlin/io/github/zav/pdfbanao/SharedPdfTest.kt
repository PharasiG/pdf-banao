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

/** Reading the PDF other apps open with PDF Banao or share with it (task 3.4). */
@RunWith(AndroidJUnit4::class)
class SharedPdfTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val pdf = "content://com.whatsapp.provider.media/item/1"

    private fun openWith(
        address: String,
        type: String = "application/pdf",
    ) = Intent(Intent.ACTION_VIEW).setDataAndType(address.toUri(), type)

    private fun share(
        address: String,
        type: String = "application/pdf",
    ) = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, address.toUri())

    @Test
    fun openWithPdfBanao() {
        assertEquals(pdf, sharedPdf(openWith(pdf), context))
    }

    @Test
    fun shareToPdfBanao() {
        assertEquals(pdf, sharedPdf(share(pdf), context))
    }

    @Test
    fun aSharedPdfOnlyInTheClipData() {
        val intent = Intent(Intent.ACTION_SEND).setType("application/pdf").apply {
            clipData = ClipData.newRawUri(null, pdf.toUri())
        }

        assertEquals(pdf, sharedPdf(intent, context))
    }

    @Test
    fun theTypeInCapitals() {
        assertEquals(pdf, sharedPdf(openWith(pdf, type = "Application/PDF"), context))
    }

    @Test
    fun notAPdf() {
        assertNull(sharedPdf(openWith(pdf, type = "image/jpeg"), context))
        assertNull(sharedPdf(share(pdf, type = "text/plain"), context))
        assertNull(sharedPdf(Intent(Intent.ACTION_MAIN), context))
        assertNull(sharedPdf(Intent(Intent.ACTION_VIEW).setType("application/pdf"), context))
        assertNull(sharedPdf(Intent(Intent.ACTION_SEND).setType("application/pdf"), context))
        val several = Intent(Intent.ACTION_SEND_MULTIPLE)
            .setType("application/pdf")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(pdf.toUri()))
        assertNull(sharedPdf(several, context))
    }

    @Test
    fun fileAddressesAndTheAppsOwnFilesAreLeftOut() {
        val ownFile = "content://${context.packageName}.files/work/view-1/unlocked.pdf"
        val privateFile = "file:///data/data/${context.packageName}/databases/pdfbanao.db"

        assertNull(sharedPdf(openWith(ownFile), context))
        assertNull(sharedPdf(openWith(privateFile), context))
        assertNull(sharedPdf(share(privateFile), context))
    }

    @Test
    fun openedAgainFromTheRecentApps() {
        val intent = openWith(pdf).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)

        assertNull(sharedPdf(intent, context))
    }

    @Test
    fun photosAreNotTakenForAPdf() {
        assertNull(sharedPdf(share(pdf, type = "image/jpeg"), context))
        assertNull(sharedPhotos(share(pdf), context))
    }
}
