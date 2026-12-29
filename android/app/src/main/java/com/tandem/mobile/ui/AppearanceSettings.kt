package com.tandem.mobile.ui

enum class TandemColorMode { LIGHT, DARK, SYSTEM, GRADIENT }

/**
 * The accent preset a device with no saved appearance choice starts on.
 *
 * <p>Indigo Dusk is an addition to the preset list, not a replacement: Ocean, Sage, Violet,
 * Graphite and Ember all stay selectable in Settings. This default only applies where there is
 * no saved choice to honour — a new install, or a stored appearance with no/unknown accent.
 * A saved accent (including a saved "OCEAN") is always preserved exactly as chosen.
 */
const val DEFAULT_TANDEM_ACCENT = "INDIGO_DUSK"

/** Every colour preset offered in Settings, in picker order. */
val TandemAccentPresets = listOf(DEFAULT_TANDEM_ACCENT, "OCEAN", "SAGE", "VIOLET", "GRAPHITE", "EMBER")

data class TandemAppearance(
    val mode: TandemColorMode,
    val accent: String,
    val background: String,
    val compact: Boolean,
    val reduceMotion: Boolean,
    val isDark: Boolean
)

/**
 * Normalises a stored accent value to a supported preset.
 *
 * <p>Known presets (and the legacy FOREST/LAVENDER/SUNSET aliases) resolve to themselves;
 * null, blank or unrecognised values mean "no saved choice" and fall back to
 * [DEFAULT_TANDEM_ACCENT] rather than overriding anything the user picked.
 */
fun normalizeAccent(accent: String?): String = when (accent?.uppercase()) {
    "INDIGO_DUSK", "OCEAN", "SAGE", "VIOLET", "GRAPHITE", "EMBER" -> accent.uppercase()
    "FOREST" -> "SAGE"
    "LAVENDER" -> "VIOLET"
    "SUNSET" -> "GRAPHITE"
    else -> DEFAULT_TANDEM_ACCENT
}

/**
 * Whether to offer the new Indigo Dusk theme once. Devices that saved an
 * appearance before Indigo Dusk existed have an older accent (often Ocean,
 * written incidentally by any appearance toggle) and never saw the new
 * theme; offer it, but keep their saved choice until they tap Try it.
 */
fun shouldShowIndigoPrompt(accent: String?, dismissed: Boolean): Boolean =
    !dismissed && normalizeAccent(accent) != DEFAULT_TANDEM_ACCENT

/** Display name for an accent preset, e.g. "Indigo Dusk" in the Settings picker. */
fun appearanceAccentLabel(accent: String?): String = when (normalizeAccent(accent)) {
    "INDIGO_DUSK" -> "Indigo Dusk"
    else -> normalizeAccent(accent).lowercase().replaceFirstChar { it.uppercase() }
}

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
        accent = normalizeAccent(accent),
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
