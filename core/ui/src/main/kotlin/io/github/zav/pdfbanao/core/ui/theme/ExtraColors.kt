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
 * @property tools the round icon of each kind of tool (decision 034).
 */
@Immutable
data class ExtraColors(
    val success: Color,
    val tools: Map<ToolKind, ToolColours>,
) {
    /** The colours of a [kind] of tool. */
    fun tool(kind: ToolKind): ToolColours = tools.getValue(kind)
}

/**
 * The kinds of job the tools do. Tools that do the same kind of job share a colour, so the colour
 * means something: both "make smaller" tools are green, both password tools are gold (decision 034).
 */
enum class ToolKind {
    IdCard,
    MakeSmaller,
    Join,
    Arrange,
    TakeOut,
    Remove,
    ToPhotos,
    Password,

    /** Sign a PDF, Write on copies, Page numbers: something written on the pages. */
    WriteOn,
}

/**
 * The two colours of a tool's round icon: the [circle] and the [icon] drawn on it. Light circles
 * are tone 90 with tone 40 icons; dark circles tone 30 with tone 80 icons. Every pair is at least
 * 5 : 1 (icons need 3 : 1).
 */
@Immutable
data class ToolColours(
    val circle: Color,
    val icon: Color,
)

internal val LightExtraColors = ExtraColors(
    success = Color(0xFF136D1F),
    tools = mapOf(
        ToolKind.IdCard to ToolColours(circle = Color(0xFFBDEFF0), icon = Color(0xFF04696C)),
        ToolKind.MakeSmaller to ToolColours(circle = Color(0xFFC5EDBF), icon = Color(0xFF136D1F)),
        ToolKind.Join to ToolColours(circle = Color(0xFFD6E3FF), icon = Color(0xFF0360A7)),
        ToolKind.Arrange to ToolColours(circle = Color(0xFFF2DAFF), icon = Color(0xFF7C479E)),
        ToolKind.TakeOut to ToolColours(circle = Color(0xFFFEDCC5), icon = Color(0xFF934B01)),
        ToolKind.Remove to ToolColours(circle = Color(0xFFFEDAD7), icon = Color(0xFFBB142D)),
        ToolKind.ToPhotos to ToolColours(circle = Color(0xFFFED8EB), icon = Color(0xFFA82879)),
        ToolKind.Password to ToolColours(circle = Color(0xFFF2E2AD), icon = Color(0xFF6B5F01)),
        ToolKind.WriteOn to ToolColours(circle = Color(0xFFD9E4ED), icon = Color(0xFF4B6170)),
    ),
)

internal val DarkExtraColors = ExtraColors(
    success = Color(0xFF95D68F),
    tools = mapOf(
        ToolKind.IdCard to ToolColours(circle = Color(0xFF024F51), icon = Color(0xFF3FDADF)),
        ToolKind.MakeSmaller to ToolColours(circle = Color(0xFF225022), icon = Color(0xFF95D68F)),
        ToolKind.Join to ToolColours(circle = Color(0xFF0E487D), icon = Color(0xFFA9C7FF)),
        ToolKind.Arrange to ToolColours(circle = Color(0xFF59396D), icon = Color(0xFFE4B5FF)),
        ToolKind.TakeOut to ToolColours(circle = Color(0xFF693C16), icon = Color(0xFFFFB781)),
        ToolKind.Remove to ToolColours(circle = Color(0xFF77302F), icon = Color(0xFFFFB4AD)),
        ToolKind.ToPhotos to ToolColours(circle = Color(0xFF712F55), icon = Color(0xFFFFAFD9)),
        ToolKind.Password to ToolColours(circle = Color(0xFF51470A), icon = Color(0xFFDBC671)),
        ToolKind.WriteOn to ToolColours(circle = Color(0xFF3E484F), icon = Color(0xFFB3CADB)),
    ),
)

internal val LocalExtraColors = staticCompositionLocalOf { LightExtraColors }

/** The app's extra colours, light or dark like the rest of [PdfBanaoTheme]. */
@Suppress("UnusedReceiverParameter") // Read like MaterialTheme.colorScheme.
val MaterialTheme.extraColors: ExtraColors
    @Composable
    @ReadOnlyComposable
    get() = LocalExtraColors.current
