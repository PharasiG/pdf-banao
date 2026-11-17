package io.github.zav.pdfbanao.core.testing

/** The ways a screen is checked: light and dark, at the normal and at 200% font size (PRD §8). */
enum class ScreenWay(
    val isDark: Boolean,
    val fontScale: Float,
) {
    Light(isDark = false, fontScale = 1f),
    Dark(isDark = true, fontScale = 1f),
    LightBigFont(isDark = false, fontScale = 2f),
    DarkBigFont(isDark = true, fontScale = 2f),
}
