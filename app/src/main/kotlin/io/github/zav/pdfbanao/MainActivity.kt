package io.github.zav.pdfbanao

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.zav.pdfbanao.core.data.SettingsRepository
import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.navigation.PdfBanaoNavHost
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * The app's only Activity. Every screen is a Compose destination inside [PdfBanaoNavHost].
 *
 * An [AppCompatActivity], so the language chosen in Settings also works on Android 8-12
 * (decision 015).
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject
    lateinit var settings: SettingsRepository

    /** Photos other apps shared with the app, waiting to open on the Arrange pages screen. */
    private val sharedPhotos = Channel<List<String>>(Channel.UNLIMITED)

    /** PDFs other apps opened with the app or shared with it, waiting to open in the viewer. */
    private val sharedPdfs = Channel<String>(Channel.UNLIMITED)

    /** False until the settings file was read; the splash screen stays until then. */
    @Volatile
    private var isThemeRead = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash screen (decision 032), until the theme is known: only a few milliseconds.
        installSplashScreen().setKeepOnScreenCondition { !isThemeRead }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // When the Activity comes back (after a turn of the phone, or after Android closed the app
        // in the background), navigation already shows the shared photos or PDF.
        if (savedInstanceState == null) receive(intent)
        addOnNewIntentListener(::receive)
        val sharedPhotoFlow = sharedPhotos.receiveAsFlow()
        val sharedPdfFlow = sharedPdfs.receiveAsFlow()
        setContent {
            // Null for the moment it takes to read the settings file: then nothing is drawn yet
            // (the splash screen stays), instead of drawing the wrong theme first.
            val theme by settings.theme.collectAsStateWithLifecycle(initialValue = null)
            val chosen = theme ?: return@setContent
            SideEffect { isThemeRead = true }
            val darkTheme = when (chosen) {
                AppTheme.FollowPhone -> isSystemInDarkTheme()
                AppTheme.Light -> false
                AppTheme.Dark -> true
            }
            // The status bar's and navigation bar's icons follow the app's theme, not the phone's.
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        lightScrim = Color.TRANSPARENT,
                        darkScrim = Color.TRANSPARENT,
                    ) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        lightScrim = LIGHT_SCRIM,
                        darkScrim = DARK_SCRIM,
                    ) { darkTheme },
                )
            }
            PdfBanaoTheme(darkTheme = darkTheme) {
                PdfBanaoNavHost(sharedPhotos = sharedPhotoFlow, sharedPdfs = sharedPdfFlow)
            }
        }
    }

    private fun receive(intent: Intent) {
        sharedPhotos(intent, this)?.let(sharedPhotos::trySend)
        sharedPdf(intent, this)?.let(sharedPdfs::trySend)
    }

    private companion object {
        // The scrims Android's own enableEdgeToEdge() uses for 3-button navigation bars.
        val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
