package com.tandem.mobile.ui

enum class TandemColorMode { LIGHT, DARK, SYSTEM, GRADIENT }

data class TandemAppearance(
    val mode: TandemColorMode,
    val accent: String,
    val background: String,
    val compact: Boolean,
    val reduceMotion: Boolean,
    val isDark: Boolean
)

fun resolveAppearance(theme: String?, accent: String?, background: String?, compact: Boolean, reduceMotion: Boolean, systemDark: Boolean): TandemAppearance {
    val mode = when (theme?.uppercase()) {
        "LIGHT" -> TandemColorMode.LIGHT
        "DARK" -> TandemColorMode.DARK
        "GRADIENT" -> TandemColorMode.GRADIENT
        "SYSTEM", null -> TandemColorMode.SYSTEM
        else -> TandemColorMode.SYSTEM
    }
    return TandemAppearance(
        mode = mode,
        accent = when (accent?.uppercase()) {
            "OCEAN", "SAGE", "VIOLET", "GRAPHITE" -> accent.uppercase()
            "FOREST" -> "SAGE"
            "LAVENDER" -> "VIOLET"
            "SUNSET" -> "GRAPHITE"
            else -> "OCEAN"
        },
        background = background?.uppercase()?.takeIf { it in setOf("CLOUD", "DUSK", "PAPER") } ?: "CLOUD",
        compact = compact,
        reduceMotion = reduceMotion,
        isDark = when (mode) { TandemColorMode.DARK -> true; TandemColorMode.LIGHT -> false; TandemColorMode.SYSTEM -> systemDark; TandemColorMode.GRADIENT -> true }
    )
}

fun nextTheme(theme: String?): String = when (theme?.uppercase()) {
    "LIGHT" -> "DARK"
    "DARK" -> "SYSTEM"
    "SYSTEM" -> "GRADIENT"
    else -> "LIGHT"
}

fun appearanceThemeLabel(theme: String?): String = when (theme?.uppercase()) {
    "LIGHT" -> "Light"
    "DARK" -> "Dark"
    "GRADIENT" -> "Gradient"
    else -> "System default"
}
