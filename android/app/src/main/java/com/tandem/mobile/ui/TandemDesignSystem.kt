package com.tandem.mobile.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ContextThemeWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.tandem.mobile.R
import kotlin.math.pow

/**
 * The spacing, elevation and shape tokens for the app.
 *
 * <p>They are exposed through composition locals so a screen can adapt to the compact setting
 * without every call site having to know about it.
 */
data class TandemSpacing(val pagePadding: Dp, val pageGap: Dp, val cardPadding: Dp)

/**
 * Elevation tokens for the app.
 *
 * <p>The preview keeps cards almost flat — a 1dp hairline plus a very soft, wide shadow — and
 * reserves real lift for the surfaces that float: the stat card, the FAB and the pill nav.
 */
data class TandemElevation(
    val cardElevation: Dp,
    val pressedElevation: Dp,
    val glow: Dp,
    /** Elevation for the one hero element on a screen. */
    val heroElevation: Dp,
    /** Elevation for surfaces that float above the page, such as the bottom bar. */
    val floatingElevation: Dp
)

val LocalTandemAppearance = compositionLocalOf {
    TandemAppearance(TandemColorMode.SYSTEM, "OCEAN", "CLOUD", compact = false, reduceMotion = false, isDark = false)
}
val LocalTandemSpacing = compositionLocalOf { TandemSpacing(20.dp, 14.dp, 18.dp) }
val LocalTandemElevation = compositionLocalOf {
    TandemElevation(cardElevation = 2.dp, pressedElevation = 0.dp, glow = 8.dp, heroElevation = 6.dp, floatingElevation = 8.dp)
}

/**
 * Corner radii from the preview, named by the surface that uses them.
 *
 * <p>Cards are 20dp, list rows 18dp, the hero/header band 28dp along its bottom edge, the
 * floating nav 28dp with a 22dp selected pill inside it, and chips fully round.
 */
internal object TandemRadii {
    val tag = 8.dp
    val iconTile = 12.dp
    val iconButton = 14.dp
    val statMini = 15.dp
    val field = 16.dp
    val segmented = 16.dp
    val segment = 12.dp
    val row = 18.dp
    val card = 20.dp
    val fab = 20.dp
    val navPill = 22.dp
    val statCard = 24.dp
    val hero = 28.dp
    val nav = 28.dp
    val sheet = 30.dp
    val pill = 999.dp
}

/**
 * The colour palette for one accent family.
 *
 * <p>Each family carries a primary, a secondary and a tertiary tone. They are picked so the three
 * sit at different points on the wheel, which is what keeps a screen from looking monochrome once
 * the surfaces are layered on top of each other.
 */
data class TandemPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val gradient: List<Color>
)

/**
 * The accent families the app ships with.
 *
 * <p>The names describe the mood of the palette rather than the literal colour, which makes the
 * choice easier to explain in the settings screen. The values are the preview's `--p-primary`,
 * `--p-sky`, `--p-mint` and `--p-g1..g3` for each palette.
 */
internal val TandemPalettes = mapOf(
    "OCEAN" to TandemPalette(
        primary = Color(0xFF0B9CE8),
        secondary = Color(0xFF3EC5F7),
        tertiary = Color(0xFF17B97B),
        gradient = listOf(Color(0xFF014B8C), Color(0xFF0B9CE8), Color(0xFF48CBF9))
    ),
    "SAGE" to TandemPalette(
        primary = Color(0xFF2F7D5B),
        secondary = Color(0xFF7FC8A9),
        tertiary = Color(0xFF17B97B),
        gradient = listOf(Color(0xFF12362A), Color(0xFF2F7D5B), Color(0xFF7FC8A9))
    ),
    "VIOLET" to TandemPalette(
        primary = Color(0xFF5B4CE0),
        secondary = Color(0xFF9B8CFF),
        tertiary = Color(0xFF12B5A0),
        gradient = listOf(Color(0xFF17135F), Color(0xFF262190), Color(0xFF6D5EF0))
    ),
    "GRAPHITE" to TandemPalette(
        primary = Color(0xFF3D5A80),
        secondary = Color(0xFF8FB8DD),
        tertiary = Color(0xFF17B97B),
        gradient = listOf(Color(0xFF0F172A), Color(0xFF2C3E57), Color(0xFF5B7A9E))
    ),
    "EMBER" to TandemPalette(
        primary = Color(0xFFE85D26),
        secondary = Color(0xFFFF9A56),
        tertiary = Color(0xFF17B97B),
        gradient = listOf(Color(0xFF5C1A05), Color(0xFFC74312), Color(0xFFFF9A56))
    )
)

/** The palette for an accent name, falling back to OCEAN for anything unrecognised. */
internal fun tandemPaletteFor(accent: String): TandemPalette =
    TandemPalettes[accent] ?: TandemPalettes.getValue("OCEAN")

/**
 * The surface colours for one palette in one brightness — the preview's `--p-*` variables.
 *
 * <p>Light surfaces are palette-tinted (ground, hairline, chip and ink all lean towards the
 * accent) and dark surfaces are deep palette tints, never plain black or neutral grey. [hair] is
 * the 1dp card border, [chip] the filled track behind segmented controls and tag chips, [nav] the
 * translucent floating-nav fill, [navy] the deep block behind the stat card, and [primarySoft] /
 * [mintSoft] / [dangerSoft] the tinted fills behind icon tiles and status chips.
 */
internal data class TandemSurfaceTokens(
    val ground: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val faint: Color,
    val hair: Color,
    val navy: Color,
    val nav: Color,
    val chip: Color,
    val primarySoft: Color,
    val mintSoft: Color,
    val dangerSoft: Color
)

/**
 * Preview surface tokens for [accent] in light or dark.
 *
 * <p>Values are copied from the preview CSS: `.phone` (OCEAN light), `.phone[data-palette=...]`
 * for the other light palettes, `.phone[data-theme=dark]` for OCEAN dark and
 * `.phone[data-theme=dark][data-palette=...]` for the sage/violet/graphite/ember dark variants.
 * One deliberate deviation: the CSS cascade leaves OCEAN's blue `--p-primary-soft` in place for
 * sage and graphite dark, so those two use their own secondary tone at the same alpha instead.
 */
internal fun tandemSurfaceTokens(accent: String, isDark: Boolean): TandemSurfaceTokens =
    if (isDark) darkSurfaceTokens(accent) else lightSurfaceTokens(accent)

private fun lightSurfaceTokens(accent: String): TandemSurfaceTokens {
    // Shared by every light palette in the preview: white cards, translucent white nav.
    val card = Color(0xFFFFFFFF)
    val nav = Color.White.copy(alpha = .94f)
    val mintSoft = Color(0xFFE0F6EC)
    val dangerSoft = Color(0xFFFDECEC)
    return when (accent) {
        "SAGE" -> TandemSurfaceTokens(
            ground = Color(0xFFF1F5EF), card = card, ink = Color(0xFF12251C),
            muted = Color(0xFF5F7268), faint = Color(0xFF93A69B), hair = Color(0xFFDDE7DA),
            navy = Color(0xFF17352A), nav = nav, chip = Color(0xFFE4EDE0),
            primarySoft = Color(0xFFE2F0E7), mintSoft = mintSoft, dangerSoft = dangerSoft
        )
        "VIOLET" -> TandemSurfaceTokens(
            ground = Color(0xFFF3F2FE), card = card, ink = Color(0xFF171236),
            muted = Color(0xFF66618C), faint = Color(0xFF9A96BD), hair = Color(0xFFE2E0F4),
            navy = Color(0xFF17135F), nav = nav, chip = Color(0xFFEAE8FB),
            primarySoft = Color(0xFFE9E6FD), mintSoft = Color(0xFFDFF6F2), dangerSoft = dangerSoft
        )
        "GRAPHITE" -> TandemSurfaceTokens(
            ground = Color(0xFFF1F5F9), card = card, ink = Color(0xFF101A29),
            muted = Color(0xFF5D6D80), faint = Color(0xFF93A3B5), hair = Color(0xFFE0E7EF),
            navy = Color(0xFF0F172A), nav = nav, chip = Color(0xFFE6ECF3),
            primarySoft = Color(0xFFE5EDF6), mintSoft = mintSoft, dangerSoft = dangerSoft
        )
        "EMBER" -> TandemSurfaceTokens(
            ground = Color(0xFFFFF5ED), card = card, ink = Color(0xFF2C1509),
            muted = Color(0xFF84655A), faint = Color(0xFFB59A8E), hair = Color(0xFFF3E2D3),
            navy = Color(0xFF36160A), nav = nav, chip = Color(0xFFFBE9DA),
            primarySoft = Color(0xFFFDEADD), mintSoft = mintSoft, dangerSoft = dangerSoft
        )
        else -> TandemSurfaceTokens(
            ground = Color(0xFFF3F5FE), card = card, ink = Color(0xFF0A1C30),
            muted = Color(0xFF64748F), faint = Color(0xFF94A3BB), hair = Color(0xFFE3E7F2),
            navy = Color(0xFF013561), nav = nav, chip = Color(0xFFE9EEF9),
            primarySoft = Color(0xFFE1F3FD), mintSoft = mintSoft, dangerSoft = dangerSoft
        )
    }
}

private fun darkSurfaceTokens(accent: String): TandemSurfaceTokens {
    // Shared by every dark palette in the preview: ink/muted/faint and the soft fills do not
    // change with the palette, only ground/card/navy/nav/chip/hair do.
    val ink = Color(0xFFE8F3FC)
    val muted = Color(0xFF93AEC6)
    val faint = Color(0xFF637D96)
    val mintSoft = Color(0xFF17B97B).copy(alpha = .16f)
    val dangerSoft = Color(0xFFE5484D).copy(alpha = .16f)
    return when (accent) {
        "SAGE" -> TandemSurfaceTokens(
            ground = Color(0xFF081A13), card = Color(0xFF0F2A1E), ink = ink,
            muted = muted, faint = faint, hair = Color(0xFF96E1BE).copy(alpha = .13f),
            navy = Color(0xFF123326), nav = Color(0xFF0A2017).copy(alpha = .94f),
            chip = Color(0xFF153526),
            // Preview cascade would keep OCEAN blue here; use sage's own sky tone instead.
            primarySoft = Color(0xFF7FC8A9).copy(alpha = .16f),
            mintSoft = mintSoft, dangerSoft = dangerSoft
        )
        "VIOLET" -> TandemSurfaceTokens(
            ground = Color(0xFF0C0A26), card = Color(0xFF171340), ink = ink,
            muted = muted, faint = faint, hair = Color(0xFFAAA0FF).copy(alpha = .15f),
            navy = Color(0xFF1D1760), nav = Color(0xFF120E3A).copy(alpha = .94f),
            chip = Color(0xFF201A58),
            primarySoft = Color(0xFF9B8CFF).copy(alpha = .16f),
            mintSoft = mintSoft, dangerSoft = dangerSoft
        )
        "GRAPHITE" -> TandemSurfaceTokens(
            ground = Color(0xFF0A1120), card = Color(0xFF141F31), ink = ink,
            muted = muted, faint = faint, hair = Color(0xFFA0B9D7).copy(alpha = .13f),
            navy = Color(0xFF182A42), nav = Color(0xFF0F1828).copy(alpha = .94f),
            chip = Color(0xFF1A2940),
            // Preview cascade would keep OCEAN blue here; use graphite's own sky tone instead.
            primarySoft = Color(0xFF8FB8DD).copy(alpha = .16f),
            mintSoft = mintSoft, dangerSoft = dangerSoft
        )
        "EMBER" -> TandemSurfaceTokens(
            ground = Color(0xFF1C0D06), card = Color(0xFF2C170C), ink = ink,
            muted = muted, faint = faint, hair = Color(0xFFFFB482).copy(alpha = .14f),
            navy = Color(0xFF3D1E0E), nav = Color(0xFF26130A).copy(alpha = .94f),
            chip = Color(0xFF3A2012),
            primarySoft = Color(0xFFFF9A56).copy(alpha = .15f),
            mintSoft = mintSoft, dangerSoft = dangerSoft
        )
        else -> TandemSurfaceTokens(
            ground = Color(0xFF071627), card = Color(0xFF0D2138), ink = ink,
            muted = muted, faint = faint, hair = Color(0xFF96C3EB).copy(alpha = .13f),
            navy = Color(0xFF0A2C4E), nav = Color(0xFF0A1C30).copy(alpha = .94f),
            chip = Color(0xFF122C47),
            primarySoft = Color(0xFF3EC5F7).copy(alpha = .14f),
            mintSoft = mintSoft, dangerSoft = dangerSoft
        )
    }
}

/** The preview surface tokens for the current appearance. */
@Composable
internal fun rememberTandemSurfaceTokens(): TandemSurfaceTokens {
    val appearance = LocalTandemAppearance.current
    return remember(appearance.accent, appearance.isDark) {
        tandemSurfaceTokens(appearance.accent, appearance.isDark)
    }
}

/**
 * The deep navy used for the stat tiles that sit inside a coloured header.
 *
 * <p>Kept for call sites that still reference the OCEAN value directly; new code should read
 * [TandemSurfaceTokens.navy] so the block follows the active palette.
 */
internal val TandemDeepNavy = Color(0xFF013561)

/** The pale lavender-grey page ground the mockup uses behind every screen (OCEAN light). */
internal val TandemPageGround = Color(0xFFF3F5FE)

@Composable
fun TandemTheme(settings: TandemSettings?, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val appearance = remember(settings, systemDark) {
        resolveAppearance(
            settings?.theme,
            settings?.accent,
            settings?.background,
            settings?.compact ?: false,
            settings?.reduceMotion ?: false,
            systemDark
        )
    }
    val colors = remember(appearance) { tandemColorScheme(appearance) }
    val typography = remember { tandemTypography() }
    val shapes = remember { tandemShapes() }
    val spacing = remember(appearance.compact) { tandemSpacing(appearance.compact) }
    val elevation = remember(appearance.compact) { tandemElevation(appearance.compact) }
    CompositionLocalProvider(
        LocalTandemAppearance provides appearance,
        LocalTandemSpacing provides spacing,
        LocalTandemElevation provides elevation
    ) {
        MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes) {
            TandemSystemBars()
            content()
        }
    }
}

/**
 * The type scale, from the preview.
 *
 * <p>The preview sets Plus Jakarta Sans with heavy weights throughout: 800 for headlines, page
 * titles, section heads, buttons and letter-spaced labels; 700 for row and card titles and chips;
 * 600 for body and meta text. No font is bundled, so [FontFamily.Default] carries the same weight
 * and tracking structure. Tracking is negative on the large sizes (the preview's -0.02em to
 * -0.03em) and positive on the small uppercase labels (0.1em to 0.12em, applied at the call site
 * for section labels).
 */
private fun tandemTypography(): Typography {
    fun style(size: Double, lineHeight: Double, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = tracking.sp
    )
    return Typography(
        // Stat-card percentage (40px/800, -0.03em) and page titles (26–27px/800, -0.025em).
        displayLarge = style(36.0, 38.0, FontWeight.ExtraBold, -1.0),
        displayMedium = style(29.0, 33.0, FontWeight.ExtraBold, -0.7),
        displaySmall = style(25.0, 29.0, FontWeight.ExtraBold, -0.6),
        headlineLarge = style(24.0, 28.0, FontWeight.ExtraBold, -0.55),
        // Hero headline (25px/800, -0.02em, line-height 1.18).
        headlineMedium = style(22.0, 26.0, FontWeight.ExtraBold, -0.44),
        headlineSmall = style(20.0, 24.0, FontWeight.Bold, -0.3),
        // Sheet title (19px) and section head / greeting (17px).
        titleLarge = style(17.0, 21.0, FontWeight.Bold, -0.2),
        titleMedium = style(15.5, 20.0, FontWeight.Bold, -0.12),
        titleSmall = style(14.0, 18.0, FontWeight.Bold),
        // Field text (15px/600), row titles and body (13–13.5px/600–700), meta (11.5–12.5px/600).
        bodyLarge = style(14.0, 20.0, FontWeight.SemiBold),
        bodyMedium = style(13.0, 18.0, FontWeight.Medium),
        bodySmall = style(12.0, 16.0, FontWeight.Medium),
        // Buttons (13.5px/800), chips (12.5px/700), uppercase labels (11px/800).
        labelLarge = style(13.0, 17.0, FontWeight.Bold),
        labelMedium = style(12.0, 15.0, FontWeight.SemiBold),
        labelSmall = style(10.5, 13.0, FontWeight.Bold, 0.5)
    )
}

/**
 * The shape scale.
 *
 * <p>Extra-small is the tag chip, small the icon tile, medium fields and segmented tracks, large
 * the 20dp card, and extra-large the hero band, floating nav and sheets.
 */
private fun tandemShapes() = Shapes(
    extraSmall = RoundedCornerShape(TandemRadii.tag),
    small = RoundedCornerShape(TandemRadii.iconTile),
    medium = RoundedCornerShape(TandemRadii.field),
    large = RoundedCornerShape(TandemRadii.card),
    extraLarge = RoundedCornerShape(TandemRadii.hero)
)

data class TandemSettings(val theme: String?, val accent: String?, val background: String?, val compact: Boolean, val reduceMotion: Boolean)

/**
 * The page background.
 *
 * <p>The preview ground is flat and palette-tinted, so the default, paper and dusk grounds are a
 * single flat colour and only gradient mode paints the palette gradient with a light wash over it.
 */
@Composable
fun TandemAppBackground(content: @Composable BoxScope.() -> Unit) {
    val appearance = LocalTandemAppearance.current
    val palette = tandemPaletteFor(appearance.accent)
    val tokens = rememberTandemSurfaceTokens()
    val gradientMode = appearance.mode == TandemColorMode.GRADIENT

    // Flat grounds paint as a solid colour (exact same colour as before);
    // only gradient mode pays for a full-screen gradient shader on every frame.
    val ground = remember(appearance, tokens) { backgroundColor(appearance, tokens) }
    val baseBrush = remember(appearance, palette) {
        if (gradientMode) {
            Brush.linearGradient(
                palette.gradient,
                start = Offset.Zero,
                end = Offset(1400f, 2600f)
            )
        } else {
            null
        }
    }

    Box(
        Modifier.fillMaxSize()
            .then(if (baseBrush != null) Modifier.background(baseBrush) else Modifier.background(ground))
    ) {
        if (gradientMode) {
            val washBrush = remember(palette) {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = .12f),
                        palette.tertiary.copy(alpha = .06f),
                        Color.Transparent
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(1200f, 2400f)
                )
            }
            Box(Modifier.fillMaxSize().background(washBrush))
        }
        content()
    }
}

@Composable
private fun TandemSystemBars() {
    val context = LocalContext.current
    val view = LocalView.current
    val window = remember(context) { context.activityOrNull()?.window }
    val colors = MaterialTheme.colorScheme
    val appearance = LocalTandemAppearance.current
    val dark = appearance.isDark
    // The hero gradient starts at the very top of every screen (login included),
    // so the status bar must be painted with the palette gradient start colour —
    // never the pale page ground, which left a white strip above the blue hero.
    val heroTop = tandemPaletteFor(appearance.accent).gradient[0]
    SideEffect {
        window?.let {
            it.statusBarColor = heroTop.toArgb()
            it.navigationBarColor = colors.background.toArgb()
            WindowCompat.getInsetsController(it, view).apply {
                // Status icons sit on the deep hero colour in every theme/palette.
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
}

private tailrec fun Context.activityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activityOrNull()
    else -> null
}

@Composable
fun rememberTandemDialogContext(): android.content.Context {
    val context = LocalContext.current
    val appearance = LocalTandemAppearance.current
    val style = when (appearance.accent to appearance.isDark) {
        "SAGE" to true -> R.style.TandemDialogDarkSage
        "SAGE" to false -> R.style.TandemDialogLightSage
        "VIOLET" to true -> R.style.TandemDialogDarkViolet
        "VIOLET" to false -> R.style.TandemDialogLightViolet
        "GRAPHITE" to true -> R.style.TandemDialogDarkGraphite
        "GRAPHITE" to false -> R.style.TandemDialogLightGraphite
        // No EMBER dialog style exists yet, so ember falls back to the OCEAN dialog theme.
        else -> if (appearance.isDark) R.style.TandemDialogDarkOcean else R.style.TandemDialogLightOcean
    }
    return remember(context, style) {
        ContextThemeWrapper(context, style)
    }
}

/**
 * The colour scheme for the current appearance.
 *
 * <p>Surfaces come from the preview tokens for the active palette and brightness: ground behind
 * everything, card for panels, chip for filled tracks, hair for outlines. The PAPER and DUSK
 * background choices still override the ground only, and gradient mode keeps its deep glass
 * surface. OCEAN light and dark resolve to exactly the values they had before the tokens existed.
 */
internal fun tandemColorScheme(appearance: TandemAppearance) = run {
    val dark = appearance.isDark
    val gradientMode = appearance.mode == TandemColorMode.GRADIENT
    val palette = tandemPaletteFor(appearance.accent)
    val tokens = tandemSurfaceTokens(appearance.accent, dark)
    val base = if (dark) darkColorScheme() else lightColorScheme()

    val background = backgroundColor(appearance, tokens)
    val surface = if (gradientMode) Color(0xFF16233F).copy(alpha = .92f) else tokens.card
    val surfaceLow = if (dark) surface.lighter(.04f) else tokens.card
    val surfaceContainer = if (dark) surface.lighter(.075f) else tokens.chip
    val surfaceHigh = if (dark) surface.lighter(.115f) else tokens.chip.lighter(.45f)
    val surfaceHighest = if (dark) surface.lighter(.16f) else tokens.chip.lighter(.25f)

    val primary = if (dark) palette.primary.lighter(.30f) else palette.primary
    val secondary = if (dark) palette.secondary.lighter(.42f) else palette.secondary
    val tertiary = if (dark) palette.tertiary.lighter(.20f) else palette.tertiary

    base.copy(
        primary = primary,
        onPrimary = readableOn(primary),
        primaryContainer = tokens.primarySoft,
        onPrimaryContainer = if (dark) Color(0xFFF2F6FF) else palette.primary.darker(.62f),
        secondary = secondary,
        onSecondary = readableOn(secondary),
        secondaryContainer = tokens.chip,
        onSecondaryContainer = if (dark) Color(0xFFE4F3FF) else palette.secondary.darker(.62f),
        tertiary = tertiary,
        onTertiary = readableOn(tertiary),
        tertiaryContainer = tokens.mintSoft,
        onTertiaryContainer = if (dark) tertiary.lighter(.55f) else palette.tertiary.darker(.66f),
        background = background,
        onBackground = tokens.ink,
        surface = surface,
        onSurface = tokens.ink,
        surfaceVariant = tokens.chip,
        onSurfaceVariant = tokens.muted,
        surfaceDim = if (dark) background.darker(.04f) else tokens.hair,
        surfaceBright = if (dark) background.lighter(.22f) else tokens.card,
        surfaceContainerLowest = if (dark) background.darker(.02f) else tokens.card,
        surfaceContainerLow = surfaceLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHighest,
        outline = tokens.faint,
        outlineVariant = tokens.hair,
        error = if (dark) Color(0xFFFF8A8E) else Color(0xFFE5484D),
        errorContainer = tokens.dangerSoft,
        onError = if (dark) Color(0xFF690005) else Color.White,
        onErrorContainer = if (dark) Color(0xFFFFDAD6) else Color(0xFF410002),
        inverseSurface = if (dark) Color(0xFFE8E1F1) else Color(0xFF2B2D36),
        inverseOnSurface = if (dark) Color(0xFF2B2D36) else Color(0xFFF4F1FA),
        inversePrimary = if (dark) palette.primary.lighter(.34f) else palette.primary.lighter(.62f),
        scrim = Color.Black.copy(alpha = .52f),
        surfaceTint = primary
    )
}

internal fun tandemSpacing(compact: Boolean) = if (compact) {
    TandemSpacing(pagePadding = 15.dp, pageGap = 11.dp, cardPadding = 15.dp)
} else {
    TandemSpacing(pagePadding = 18.dp, pageGap = 12.dp, cardPadding = 16.dp)
}

internal fun tandemElevation(compact: Boolean) = if (compact) {
    TandemElevation(cardElevation = 1.dp, pressedElevation = 0.dp, glow = 4.dp, heroElevation = 3.dp, floatingElevation = 6.dp)
} else {
    TandemElevation(cardElevation = 2.dp, pressedElevation = 0.dp, glow = 9.dp, heroElevation = 7.dp, floatingElevation = 8.dp)
}

/**
 * Picks a readable foreground for a background.
 *
 * <p>Uses the relative luminance of the colour rather than a fixed lightness threshold, so the
 * accent tones all end up with the correct contrast.
 */
private fun readableOn(color: Color): Color {
    fun linear(channel: Float) =
        if (channel <= .04045f) channel / 12.92f else ((channel + .055f) / 1.055f).toDouble().pow(2.4).toFloat()
    val luminance = .2126f * linear(color.red) + .7152f * linear(color.green) + .0722f * linear(color.blue)
    return if (luminance > .179f) Color(0xFF16181F) else Color.White
}

/**
 * The page ground for an appearance: the preview token ground, unless the user picked the PAPER
 * or DUSK background style or gradient mode, which keep their own grounds.
 */
private fun backgroundColor(appearance: TandemAppearance, tokens: TandemSurfaceTokens): Color = when {
    appearance.mode == TandemColorMode.GRADIENT -> Color(0xFF0D1728)
    appearance.isDark && appearance.background == "PAPER" -> Color(0xFF1F1C17)
    appearance.isDark && appearance.background == "DUSK" -> Color(0xFF16131F)
    appearance.background == "PAPER" -> Color(0xFFFAF7F0)
    appearance.background == "DUSK" -> Color(0xFFF0EEFA)
    else -> tokens.ground
}

/** Lightens a colour towards white. */
internal fun Color.lighter(amount: Float) = Color(
    red = red + (1f - red) * amount,
    green = green + (1f - green) * amount,
    blue = blue + (1f - blue) * amount,
    alpha = alpha
)

/** Darkens a colour towards black. */
internal fun Color.darker(amount: Float) = Color(red * (1f - amount), green * (1f - amount), blue * (1f - amount), alpha)
