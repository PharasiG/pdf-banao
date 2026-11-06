package io.github.zav.pdfbanao.core.data

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The WhatsApp apps a PDF can be sent to straight from the Done screen (PRD F6). */
enum class WhatsAppApp(
    val packageName: String,
) {
    WhatsApp(packageName = "com.whatsapp"),
    Business(packageName = "com.whatsapp.w4b"),
}

/** Which WhatsApp apps are on the phone. */
interface WhatsAppApps {
    /** The WhatsApp apps that are installed and can receive a PDF, WhatsApp first. */
    fun installed(): List<WhatsAppApp>
}

/**
 * Asks Android whether each WhatsApp app can receive a PDF. Since Android 11 the app can only see
 * other apps it names in its manifest (`<queries>` in this module's AndroidManifest.xml), so it
 * doesn't need to see the whole list of the phone's apps.
 */
internal class AndroidWhatsAppApps @Inject constructor(
    @ApplicationContext private val context: Context,
) : WhatsAppApps {
    override fun installed(): List<WhatsAppApp> = WhatsAppApp.entries.filter { app ->
        val send = Intent(Intent.ACTION_SEND).setType(PDF_MIME_TYPE).setPackage(app.packageName)
        context.packageManager.queryIntentActivities(send, 0).isNotEmpty()
    }
}
