package io.github.zav.pdfbanao.core.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalLocale
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Locale

/**
 * A file size as people read it, like "380 kB" or "2.4 MB" (PRD §3: show file size everywhere),
 * in the app's language: see [fileSizeText].
 */
@Composable
@ReadOnlyComposable
fun formatFileSize(sizeBytes: Long): String =
    fileSizeText(sizeBytes, LocalLocale.current.platformLocale)

/**
 * [sizeBytes] the way Android's own short file size writes it ("380 kB", "2.4 MB", "1.0 MB"; 1 kB
 * = 1000 bytes, decision 011), but with "B", "kB", "MB" and "GB" always in English letters, as
 * PRD §7 asks ("Keep KB, MB in English in all languages"). Android's formatter writes them in the
 * phone's language ("केबी", "एमबी" in Hindi; found in task 5.1). The number is written the
 * [locale]'s way.
 */
fun fileSizeText(
    sizeBytes: Long,
    locale: Locale,
): String {
    // Like Android: the size as a Float, divided by 1000 while it is over 900.
    var value = sizeBytes.coerceAtLeast(0).toFloat()
    var unit = 0
    while (value > UNIT_STEP_OVER && unit < UNITS.lastIndex) {
        value /= UNIT_SIZE
        unit++
    }
    val digits = when {
        unit == 0 || value >= HUNDRED -> 0
        value < 1f -> 2
        value < TEN -> 1
        else -> 0
    }
    val number = NumberFormat.getInstance(locale).apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
        isGroupingUsed = false
        if (this is DecimalFormat) roundingMode = RoundingMode.HALF_UP
    }
    return number.format(value.toDouble()) + " " + UNITS[unit]
}

/**
 * A size checked against a limit, like a photo made "under 50 KB" (decision 037): in kB with one
 * decimal, rounded down, so 49,789 bytes is "49.7 kB", never "50 kB", which would look like it is
 * not under the limit. From 1 MB, the same as [fileSizeText].
 */
fun limitSizeText(
    sizeBytes: Long,
    locale: Locale,
): String {
    if (sizeBytes >= BYTES_PER_MB) return fileSizeText(sizeBytes, locale)
    val tenths = sizeBytes.coerceAtLeast(0) / BYTES_PER_TENTH_KB
    val number = NumberFormat.getInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
        isGroupingUsed = false
    }
    return number.format(tenths / TEN.toDouble()) + " " + UNITS[1]
}

/** [limitSizeText] in the app's language. */
@Composable
@ReadOnlyComposable
fun formatLimitSize(sizeBytes: Long): String =
    limitSizeText(sizeBytes, LocalLocale.current.platformLocale)

private const val BYTES_PER_MB = 1_000_000L
private const val BYTES_PER_TENTH_KB = 100L

/** Not translated (PRD §7). */
private val UNITS = listOf("B", "kB", "MB", "GB", "TB")
private const val UNIT_SIZE = 1000f
private const val UNIT_STEP_OVER = 900f
private const val HUNDRED = 100f
private const val TEN = 10f
