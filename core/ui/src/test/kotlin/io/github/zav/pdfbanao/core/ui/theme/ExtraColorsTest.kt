package io.github.zav.pdfbanao.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.zav.pdfbanao.core.ui.component.ToolLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The extra colours are easy to see, in light and in dark (decisions 033 and 034). */
class ExtraColorsTest {
    private val palettes = mapOf("light" to LightExtraColors, "dark" to DarkExtraColors)

    /** WCAG's contrast ratio, from 1 : 1 (the same colour) to 21 : 1 (black on white). */
    private fun contrast(
        a: Color,
        b: Color,
    ): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun everyKindOfToolHasColoursInLightAndDark() {
        palettes.forEach { (name, palette) ->
            assertEquals(name, ToolKind.entries.toSet(), palette.tools.keys)
        }
    }

    @Test
    fun everyToolIconStandsOutFromItsCircle() {
        // Icons need 3 : 1; the colours were made for at least 5 : 1.
        palettes.forEach { (name, palette) ->
            palette.tools.forEach { (kind, colours) ->
                val ratio = contrast(colours.circle, colours.icon)
                assertTrue("$name $kind: $ratio : 1", ratio >= 4.9f)
            }
        }
    }

    @Test
    fun theDoneTickStandsOutFromTheBackground() {
        assertTrue(contrast(LightExtraColors.success, LightColors.background) >= 4.5f)
        assertTrue(contrast(DarkExtraColors.success, DarkColors.background) >= 4.5f)
    }

    @Test
    fun toolsOfTheSameKindShareAColour() {
        assertEquals(ToolLook.Lock.kind, ToolLook.Unlock.kind)
        assertEquals(ToolKind.Password, ToolLook.Lock.kind)
    }
}
