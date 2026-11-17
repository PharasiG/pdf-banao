package io.github.zav.pdfbanao.core.ui.text

import android.content.Context
import android.content.res.Configuration
import android.text.format.Formatter
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The app's file sizes match Android's own in English (so English screens look as before), and
 * keep "kB" and "MB" in English in Hindi, where Android's own writes them in Hindi letters.
 */
@RunWith(AndroidJUnit4::class)
class FileSizeAndroidTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun contextIn(locale: Locale): Context {
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        return context.createConfigurationContext(configuration)
    }

    private val sizes = listOf(
        1_000L, 4_321, 9_999, 10_049, 87_400, 99_950, 141_000, 149_500, 245_000, 899_999,
        900_001, 1_000_000, 1_250_000, 1_800_000, 2_349_999, 2_400_000, 9_950_000, 19_512_050,
        123_456_789, 999_999_999, 1_500_000_000,
    )

    @Test
    fun englishIsExactlyAndroidsOwn() {
        val english = contextIn(Locale.US)
        sizes.forEach { bytes ->
            assertEquals(
                "$bytes bytes",
                Formatter.formatShortFileSize(english, bytes),
                fileSizeText(bytes, Locale.US),
            )
        }
    }

    @Test
    fun hindiKeepsTheUnitsInEnglish() {
        val hindi = Locale.forLanguageTag("hi-IN")
        val android = Formatter.formatShortFileSize(contextIn(hindi), 141_000)

        // Android's own writes "141 केबी"; the app writes "141 kB" (PRD §7).
        assertFalse(android, android.contains("kB"))
        assertEquals("141 kB", fileSizeText(141_000, hindi))
        assertEquals("1.8 MB", fileSizeText(1_800_000, hindi))
    }
}
