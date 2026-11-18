package io.github.zav.pdfbanao.feature.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.net.toUri
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.zav.pdfbanao.core.data.openPdfFolderIntent
import javax.inject.Inject

/**
 * The address "Send feedback" writes to (PRD F18). Empty until the owner chooses one (question 12
 * in docs/QUESTIONS.md); while it is empty, Settings doesn't show "Send feedback" (decision 032).
 */
internal const val FEEDBACK_EMAIL = ""

/** What Settings' "Where your files are saved" and "About" parts need to know (decision 032). */
interface AboutThisApp {
    /** The app's version, like "0.1.0". */
    val versionName: String

    /** True if the phone has a Files app that can open the folder with the app's PDFs. */
    fun canOpenPdfFolder(): Boolean

    /** True if the app has an address for feedback and the phone has an email app. */
    fun canSendFeedback(): Boolean
}

internal class AndroidAboutThisApp @Inject constructor(
    @ApplicationContext private val context: Context,
) : AboutThisApp {
    override val versionName: String by lazy {
        val packageManager = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(context.packageName, 0)
        }
        info.versionName.orEmpty()
    }

    // Android 8's own Files app says it can open a folder, then crashes ("Invalid URI"): it only
    // opens whole storages. Checked working on Android 12 and 13; Android 9-11 weren't tried, so
    // they show where the files are without the button (decision 032).
    override fun canOpenPdfFolder(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && canStart(openPdfFolderIntent())

    override fun canSendFeedback(): Boolean =
        FEEDBACK_EMAIL.isNotBlank() && canStart(feedbackIntent(subject = "", details = ""))

    // The manifest names these two kinds of apps (<queries>), so Android 11+ lets the app see them.
    private fun canStart(intent: Intent): Boolean =
        intent.resolveActivity(context.packageManager) != null
}

/**
 * Opens the phone's email app with a new email to [FEEDBACK_EMAIL] (PRD F18). [details] (the app's
 * and Android's versions) is under the space for the message; the person sees everything before
 * sending, and nothing is sent without them.
 */
internal fun feedbackIntent(
    subject: String,
    details: String,
): Intent = Intent(Intent.ACTION_SENDTO, "mailto:".toUri())
    .putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL))
    .putExtra(Intent.EXTRA_SUBJECT, subject)
    .putExtra(Intent.EXTRA_TEXT, "\n\n\n$details")

@Module
@InstallIn(SingletonComponent::class)
internal interface AboutModule {
    @Binds
    fun aboutThisApp(about: AndroidAboutThisApp): AboutThisApp
}
