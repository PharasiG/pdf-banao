package io.github.zav.pdfbanao.core.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * [instant]'s date in the phone's time zone, the way the app's language writes dates, like
 * "12 Nov 2026" (or "12 नव॰ 2026" in Hindi).
 */
@Composable
@ReadOnlyComposable
fun formatDate(instant: Instant): String {
    // The app's language: changing it redraws this.
    val locale = LocalConfiguration.current.locales[0]
    return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(locale)
        .withZone(ZoneId.systemDefault())
        .format(instant)
}
