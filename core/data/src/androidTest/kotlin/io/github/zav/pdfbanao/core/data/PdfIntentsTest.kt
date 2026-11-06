package io.github.zav.pdfbanao.core.data

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The messages that hand a PDF to other apps (PRD F6). */
@RunWith(AndroidJUnit4::class)
class PdfIntentsTest {
    private val pdf = "content://media/external_primary/file/7"

    private fun Intent.stream(): Uri? =
        IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)

    private fun Intent.letsReadThePdf() {
        assertTrue(flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun whatsAppGetsThePdfAsAFile() {
        val intent = sharePdfWithAppIntent(pdf, WhatsAppApp.WhatsApp.packageName)

        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("com.whatsapp", intent.`package`)
        assertEquals("application/pdf", intent.type)
        assertEquals(pdf.toUri(), intent.stream())
        assertEquals(pdf.toUri(), intent.clipData?.getItemAt(0)?.uri)
        intent.letsReadThePdf()
    }

    @Test
    fun whatsAppBusinessHasItsOwnApp() {
        val intent = sharePdfWithAppIntent(pdf, WhatsAppApp.Business.packageName)

        assertEquals("com.whatsapp.w4b", intent.`package`)
    }

    @Test
    fun shareOpensAndroidsShareMenuWithThePdf() {
        val intent = sharePdfIntent(pdf, "Share PDF")

        assertEquals(Intent.ACTION_CHOOSER, intent.action)
        assertEquals("Share PDF", intent.getCharSequenceExtra(Intent.EXTRA_TITLE))
        val send = IntentCompat.getParcelableExtra(
            intent,
            Intent.EXTRA_INTENT,
            Intent::class.java,
        )!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("application/pdf", send.type)
        assertEquals(pdf.toUri(), send.stream())
        assertEquals(null, send.`package`)
        send.letsReadThePdf()
    }

    @Test
    fun openShowsThePdfInAViewer() {
        val intent = openPdfIntent(pdf)

        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(pdf.toUri(), intent.data)
        assertEquals("application/pdf", intent.type)
        intent.letsReadThePdf()
    }
}
