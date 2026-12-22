package com.antigem.poolaim

data class Theme(val name: String, val rgb: Triple<Int, Int, Int>)

object ThemeManager {
    val THEMES = listOf(
        Theme("Classic White", Triple(255, 255, 255)),
        Theme("Neon Green", Triple(57, 255, 20)),
        Theme("Cyber Cyan", Triple(0, 229, 255)),
        Theme("Hot Pink", Triple(255, 64, 160)),
        Theme("Solar Amber", Triple(255, 193, 7)),
        Theme("Crimson", Triple(255, 82, 82)),
        Theme("Violet", Triple(179, 136, 255))
    )

    fun nextTheme(currentRgb: Triple<Int, Int, Int>): Theme {
        val index = THEMES.indexOfFirst { it.rgb == currentRgb }
        if (index == -1) return THEMES[0]
        return THEMES[(index + 1) % THEMES.size]
    }
}
