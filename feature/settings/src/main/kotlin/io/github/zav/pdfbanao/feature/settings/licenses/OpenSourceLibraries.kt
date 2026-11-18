package io.github.zav.pdfbanao.feature.settings.licenses

import android.content.Context
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.util.withContext
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An open-source library the app is made with (Settings → Open-source licenses, decision 032). */
data class OpenSourceLibrary(
    val name: String,
    /** Its version, like "1.13.0", or empty if unknown. */
    val version: String,
    val licenses: List<LicenseText>,
)

/** A library's license: its name, and its full text or (if the app doesn't have it) its address. */
data class LicenseText(
    val name: String,
    val text: String?,
    val url: String?,
)

/** The libraries the app is made with, and their licenses. */
interface OpenSourceLibraries {
    /** Every library, by name, A to Z. */
    suspend fun all(): List<OpenSourceLibrary>
}

/**
 * [OpenSourceLibraries] from `res/raw/aboutlibraries.json`, which the AboutLibraries Gradle plugin
 * makes from each library's own information while the app is built (`app/build.gradle.kts`). The
 * full texts of the licenses come from `app/aboutlibraries/licenses/`.
 */
internal class AboutLibrariesList @Inject constructor(
    @ApplicationContext private val context: Context,
) : OpenSourceLibraries {
    override suspend fun all(): List<OpenSourceLibrary> = withContext(Dispatchers.IO) {
        Libs.Builder()
            .withContext(context)
            .build()
            .libraries
            .map { library ->
                OpenSourceLibrary(
                    name = library.name,
                    version = library.artifactVersion.orEmpty(),
                    licenses = library.licenses.map { license ->
                        LicenseText(
                            name = license.name,
                            text = license.licenseContent?.takeIf {
                                it.isNotBlank()
                            }?.let(::reflow),
                            url = license.url?.takeIf { it.isNotBlank() },
                        )
                    },
                )
            }
            // Some libraries come twice (for Android and for other platforms): once is enough.
            .distinctBy { it.name to it.licenses }
            .sortedBy { it.name.lowercase() }
    }
}

/**
 * A license text written for a wide plain-text page (short lines, spaces to centre the title) as
 * paragraphs that fill a phone's screen: lines of one paragraph are joined, extra spaces go, and
 * empty lines still separate paragraphs.
 */
internal fun reflow(text: String): String = text
    .lines()
    .joinToString(separator = LINE_BREAK) { it.trim() }
    .split(PARAGRAPH_BREAK)
    .map { paragraph -> paragraph.replace(SPACES, " ").trim() }
    .filter { it.isNotEmpty() }
    .joinToString(separator = LINE_BREAK + LINE_BREAK)

private const val LINE_BREAK = "\n"

/** One or more empty lines. */
private val PARAGRAPH_BREAK = Regex("\n{2,}")

/** Line breaks, spaces and tabs inside a paragraph. */
private val SPACES = Regex("\\s+")

@Module
@InstallIn(SingletonComponent::class)
internal interface LicensesModule {
    @Binds
    fun openSourceLibraries(list: AboutLibrariesList): OpenSourceLibraries
}
