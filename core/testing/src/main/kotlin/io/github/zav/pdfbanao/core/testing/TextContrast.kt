package io.github.zav.pdfbanao.core.testing

import android.graphics.Bitmap
import android.graphics.Color
import com.google.android.apps.common.testing.accessibility.framework.replacements.Rect
import com.google.android.apps.common.testing.accessibility.framework.uielement.AccessibilityHierarchy
import com.google.android.apps.common.testing.accessibility.framework.uielement.ViewHierarchyElement
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Text on [screen] that stands out too little from its background: under WCAG's 4.5 : 1 (PRD §8,
 * task 5.2). Compose doesn't tell accessibility services its text colours, so they are measured on
 * the screenshot: in each text's box the most common colour is the background, and the most common
 * clearly different one is the text. (The framework's own guess picked edge-smoothing shades as
 * the text colour: "Share all", #161B2B on #DEE1F8, came out 2.94 : 1.)
 *
 * Left out: greyed-out (disabled) things and their text, which may be pale (WCAG 1.4.3), text
 * boxes (a selected name shows its selection colour), and text under [covered] areas, like the
 * keyboard.
 */
internal fun lowContrastText(
    hierarchy: AccessibilityHierarchy,
    screen: Bitmap,
    covered: List<android.graphics.Rect>,
): List<String> = hierarchy.activeWindow.allViews
    .filter { it.isPlainText() && covered.none { area -> area.overlaps(it.boundsInScreen) } }
    .mapNotNull { element ->
        val ratio = textContrast(screen, element.boundsInScreen) ?: return@mapNotNull null
        if (ratio >= MIN_TEXT_CONTRAST) return@mapNotNull null
        "TextContrast: ${element.className} \"${element.text}\" at ${element.boundsInScreen}: " +
            String.format(Locale.ROOT, "%.2f : 1, needs %.1f : 1", ratio, MIN_TEXT_CONTRAST)
    }

/** True if this, or what it is part of (a button for its text), is disabled. */
internal fun ViewHierarchyElement.isGreyedOut(): Boolean =
    generateSequence(this) { it.parentView }.any { !it.isEnabled }

/** Visible text that isn't in a text box and isn't greyed out. */
private fun ViewHierarchyElement.isPlainText(): Boolean = className?.toString() == TEXT_VIEW &&
    isVisibleToUser == true &&
    !text?.toString().isNullOrBlank() &&
    isEditable != true &&
    !isGreyedOut()

private fun android.graphics.Rect.overlaps(other: Rect): Boolean =
    left < other.right && other.left < right && top < other.bottom && other.top < bottom

/** The text's contrast in [bounds] of [screen], or null if no text shows there. */
private fun textContrast(
    screen: Bitmap,
    bounds: Rect,
): Double? {
    val left = bounds.left.coerceIn(0, screen.width)
    val top = bounds.top.coerceIn(0, screen.height)
    val width = bounds.right.coerceIn(0, screen.width) - left
    val height = bounds.bottom.coerceIn(0, screen.height) - top
    if (width < 2 || height < 2) return null
    val pixels = IntArray(width * height)
    screen.getPixels(pixels, 0, width, left, top, width, height)
    val counts = HashMap<Int, Int>()
    pixels.forEach { counts.merge(it or OPAQUE, 1, Int::plus) }
    val byCount = counts.entries.sortedByDescending { it.value }
    val background = byCount.first().key
    return byCount.drop(1)
        .firstOrNull { contrast(it.key, background) >= CLEARLY_DIFFERENT }
        ?.let { contrast(it.key, background) }
}

/** WCAG's contrast ratio of two colours, from 1 (the same) to 21 (black on white). */
internal fun contrast(
    first: Int,
    second: Int,
): Double {
    val a = luminance(first)
    val b = luminance(second)
    return (max(a, b) + FLARE) / (min(a, b) + FLARE)
}

/** WCAG's relative luminance of a colour (its sRGB channels made linear, then weighed). */
private fun luminance(color: Int): Double {
    fun channel(value: Int): Double {
        val c = value / CHANNEL_MAX
        return if (c <= SRGB_LINEAR_UP_TO) {
            c / SRGB_LINEAR_DIVISOR
        } else {
            ((c + SRGB_OFFSET) / (1 + SRGB_OFFSET)).pow(SRGB_GAMMA)
        }
    }
    return RED_WEIGHT * channel(Color.red(color)) +
        GREEN_WEIGHT * channel(Color.green(color)) +
        BLUE_WEIGHT * channel(Color.blue(color))
}

// WCAG 2's numbers for contrast (https://www.w3.org/TR/WCAG21/#dfn-relative-luminance).
private const val FLARE = 0.05
private const val CHANNEL_MAX = 255.0
private const val SRGB_LINEAR_UP_TO = 0.03928
private const val SRGB_LINEAR_DIVISOR = 12.92
private const val SRGB_OFFSET = 0.055
private const val SRGB_GAMMA = 2.4
private const val RED_WEIGHT = 0.2126
private const val GREEN_WEIGHT = 0.7152
private const val BLUE_WEIGHT = 0.0722

/** WCAG 2 AA for text (PRD §8). */
internal const val MIN_TEXT_CONTRAST = 4.5

/** Colours closer than this are the background's own edge-smoothing shades, not text. */
private const val CLEARLY_DIFFERENT = 1.2

private const val OPAQUE = 0xFF000000.toInt()

private const val TEXT_VIEW = "android.widget.TextView"
