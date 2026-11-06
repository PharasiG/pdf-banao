package io.github.zav.pdfbanao

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.navigation.PdfBanaoNavHost
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/** The app's only Activity. Every screen is a Compose destination inside [PdfBanaoNavHost]. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    /** Photos other apps shared with the app, waiting to open on the Arrange pages screen. */
    private val sharedPhotos = Channel<List<String>>(Channel.UNLIMITED)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // When the Activity comes back (after a turn of the phone, or after Android closed the app
        // in the background), navigation already shows the shared photos.
        if (savedInstanceState == null) receive(intent)
        addOnNewIntentListener(::receive)
        val sharedPhotoFlow = sharedPhotos.receiveAsFlow()
        setContent {
            PdfBanaoTheme {
                PdfBanaoNavHost(sharedPhotos = sharedPhotoFlow)
            }
        }
    }

    private fun receive(intent: Intent) {
        sharedPhotos(intent, this)?.let(sharedPhotos::trySend)
    }
}
