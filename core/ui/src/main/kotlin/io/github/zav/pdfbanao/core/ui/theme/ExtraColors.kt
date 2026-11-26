package io.github.zav.pdfbanao.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Colours the app needs beyond Material's colour scheme, each in a light and a dark version, made
 * the same way as the others (decision 003: a tone of a base colour, with the contrast checked).
 * Read them with `MaterialTheme.extraColors`.
 *
 * @property success "it worked": the tick on the Done screen's page picture (decision 033).
 *   Green, tone 40 in light (6 : 1 on the background), tone 80 in dark (10 : 1).
 */
@Immutable
data class ExtraColors(
    val success: Color,
)

internal val LightExtraColors = ExtraColors(
    success = Color(0xFF136D1F),
)

internal val DarkExtraColors = ExtraColors(
    success = Color(0xFF95D68F),
)

internal val LocalExtraColors = staticCompositionLocalOf { LightExtraColors }

/** The app's extra colours, light or dark like the rest of [PdfBanaoTheme]. */
@Suppress("UnusedReceiverParameter") // Read like MaterialTheme.colorScheme.
val MaterialTheme.extraColors: ExtraColors
    @Composable
    @ReadOnlyComposable
    get() = LocalExtraColors.current
