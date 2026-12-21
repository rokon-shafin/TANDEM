package com.tandem.mobile.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ContextThemeWrapper
import androidx.compose.foundation.BorderStroke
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
 * <p>Cards sit on soft, wide shadows rather than hard borders so the interface reads as layered
 * paper rather than a stack of outlined boxes.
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
    TandemElevation(cardElevation = 2.dp, pressedElevation = 0.dp, glow = 8.dp, heroElevation = 6.dp, floatingElevation = 3.dp)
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
 * choice easier to explain in the settings screen.
 */
internal val TandemPalettes = mapOf(
    "OCEAN" to TandemPalette(
        primary = Color(0xFF0B9CE8),
        secondary = Color(0xFF3EC5F7),
        tertiary = Color(0xFF17B97B),
        gradient = listOf(Color(0xFF014B8C), Color(0xFF0B9CE8), Color(0xFF48CBF9))
    ),
    "SAGE" to TandemPalette(
        primary = Color(0xFF17B97B),
        secondary = Color(0xFF3EC5F7),
        tertiary = Color(0xFF0B9CE8),
        gradient = listOf(Color(0xFF0A5B4E), Color(0xFF17B97B), Color(0xFF7FE3C0))
    ),
    "VIOLET" to TandemPalette(
        primary = Color(0xFF8B7BFF),
        secondary = Color(0xFF48CBF9),
        tertiary = Color(0xFF17B97B),
        gradient = listOf(Color(0xFF17135F), Color(0xFF262190), Color(0xFF6E63D6))
    ),
    "GRAPHITE" to TandemPalette(
        primary = Color(0xFF4A5A68),
        secondary = Color(0xFF6B7C90),
        tertiary = Color(0xFF17B97B),
        gradient = listOf(Color(0xFF1F2E3C), Color(0xFF39495A), Color(0xFF6B7C90))
    ),
    "EMBER" to TandemPalette(
        primary = Color(0xFFE8613C),
        secondary = Color(0xFFF0913C),
        tertiary = Color(0xFF0B9CE8),
        gradient = listOf(Color(0xFF6E1F14), Color(0xFFE8613C), Color(0xFFF5A05C))
    )
)

/**
 * The deep navy used for the stat tiles that sit inside a coloured header.
 *
 * <p>The mockup draws these as solid dark blocks against the bright header gradient, which is what
 * gives the screen its depth.
 */
internal val TandemDeepNavy = Color(0xFF013561)

/** The pale lavender-grey page ground the mockup uses behind every screen. */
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
 * The type scale.
 *
 * <p>Every style is tightened a little from the Material default. The tracking is negative on the
 * large sizes, which is what gives the headlines their sense of precision, and positive on the
 * small label sizes, which keeps the letter-spaced section headers legible.
 */
private fun tandemTypography(): Typography {
    val base = Typography()

    fun TextStyle.tighten(weight: FontWeight, tracking: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified) =
        copy(fontFamily = FontFamily.SansSerif, fontWeight = weight, letterSpacing = tracking)

    return base.copy(
        displayLarge = base.displayLarge.tighten(FontWeight.Bold, (-1.4).sp),
        displayMedium = base.displayMedium.tighten(FontWeight.Bold, (-1).sp),
        displaySmall = base.displaySmall.tighten(FontWeight.Bold, (-.6).sp),
        headlineLarge = base.headlineLarge.tighten(FontWeight.SemiBold, (-.8).sp),
        headlineMedium = base.headlineMedium.tighten(FontWeight.SemiBold, (-.6).sp),
        headlineSmall = base.headlineSmall.tighten(FontWeight.SemiBold, (-.4).sp),
        titleLarge = base.titleLarge.tighten(FontWeight.SemiBold, (-.25).sp),
        titleMedium = base.titleMedium.tighten(FontWeight.SemiBold),
        titleSmall = base.titleSmall.tighten(FontWeight.Medium),
        bodyLarge = base.bodyLarge.tighten(FontWeight.Normal),
        bodyMedium = base.bodyMedium.tighten(FontWeight.Normal),
        bodySmall = base.bodySmall.tighten(FontWeight.Normal),
        labelLarge = base.labelLarge.tighten(FontWeight.SemiBold, .1.sp),
        labelMedium = base.labelMedium.tighten(FontWeight.Medium, .2.sp),
        labelSmall = base.labelSmall.tighten(FontWeight.Medium, .4.sp)
    )
}

/**
 * The shape scale.
 *
 * <p>The corners are generous — this is what separates a considered interface from a default one —
 * but the scale stays monotonic so nested surfaces always look deliberate.
 */
private fun tandemShapes() = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

data class TandemSettings(val theme: String?, val accent: String?, val background: String?, val compact: Boolean, val reduceMotion: Boolean)

/**
 * The page background.
 *
 * <p>Three layers stack up: a base tint, a soft directional wash that gives the page a light
 * source, and a second wash in the complementary direction so the corners fall away. The effect is
 * subtle enough that content always wins the eye, but it stops the page from reading as flat.
 */
@Composable
fun TandemAppBackground(content: @Composable BoxScope.() -> Unit) {
    val appearance = LocalTandemAppearance.current
    val colors = MaterialTheme.colorScheme
    val palette = TandemPalettes[appearance.accent] ?: TandemPalettes.getValue("OCEAN")

    val baseBrush = remember(appearance.background, appearance.mode, appearance.isDark) {
        when {
            appearance.mode == TandemColorMode.GRADIENT -> Brush.linearGradient(
                palette.gradient,
                start = Offset.Zero,
                end = Offset(1400f, 2600f)
            )
            appearance.isDark -> Brush.linearGradient(
                listOf(Color(0xFF14171F), Color(0xFF10131A)),
                start = Offset.Zero,
                end = Offset(900f, 2000f)
            )
            appearance.background == "PAPER" -> Brush.linearGradient(
                listOf(Color(0xFFFBF8F1), Color(0xFFF4EFE4)),
                start = Offset.Zero,
                end = Offset(900f, 2000f)
            )
            appearance.background == "DUSK" -> Brush.linearGradient(
                listOf(Color(0xFFF1EFFA), Color(0xFFE7E4F5)),
                start = Offset.Zero,
                end = Offset(900f, 2000f)
            )
            else -> Brush.linearGradient(
                listOf(TandemPageGround, TandemPageGround),
                start = Offset.Zero,
                end = Offset(900f, 2000f)
            )
        }
    }

    val washBrush = remember(appearance.background, appearance.accent, appearance.mode) {
        val tint = if (appearance.mode == TandemColorMode.GRADIENT) Color.White else palette.primary
        val complement = if (appearance.mode == TandemColorMode.GRADIENT) palette.tertiary else palette.secondary
        // The mockup keeps the page ground flat, so the wash stays very light in the default mode.
        val washAlpha = if (appearance.mode == TandemColorMode.GRADIENT) .12f else .03f
        Brush.linearGradient(
            colors = listOf(
                tint.copy(alpha = washAlpha),
                complement.copy(alpha = washAlpha / 2f),
                Color.Transparent
            ),
            start = Offset(0f, 0f),
            end = Offset(1200f, 2400f)
        )
    }

    Box(Modifier.fillMaxSize().background(baseBrush)) {
        Box(Modifier.fillMaxSize().background(washBrush))
        content()
    }
}

@Composable
private fun TandemSystemBars() {
    val context = LocalContext.current
    val view = LocalView.current
    val window = remember(context) { context.activityOrNull()?.window }
    val colors = MaterialTheme.colorScheme
    val dark = LocalTandemAppearance.current.isDark
    SideEffect {
        window?.let {
            it.statusBarColor = colors.background.toArgb()
            it.navigationBarColor = colors.background.toArgb()
            WindowCompat.getInsetsController(it, view).apply {
                isAppearanceLightStatusBars = !dark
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
        else -> if (appearance.isDark) R.style.TandemDialogDarkOcean else R.style.TandemDialogLightOcean
    }
    return remember(context, style) {
        ContextThemeWrapper(context, style)
    }
}

/**
 * The colour scheme for the current appearance.
 *
 * <p>The light scheme is built from near-white surfaces with a faint cool cast, so the palette's
 * accent colour is the only saturated thing on screen. The dark scheme keeps a blue-black base
 * rather than a neutral grey, which makes the accent tones glow instead of sitting on top.
 */
internal fun tandemColorScheme(appearance: TandemAppearance) = run {
    val dark = appearance.isDark
    val palette = TandemPalettes[appearance.accent] ?: TandemPalettes.getValue("OCEAN")
    val base = if (dark) darkColorScheme() else lightColorScheme()

    val background = backgroundColor(appearance.background, dark, appearance.mode == TandemColorMode.GRADIENT)
    val surface = when {
        appearance.mode == TandemColorMode.GRADIENT -> Color(0xFF16233F).copy(alpha = .92f)
        dark -> Color(0xFF14213A)
        else -> Color(0xFFFFFFFF)
    }
    val surfaceLow = if (dark) surface.lighter(.04f) else Color(0xFFFBFCFE)
    val surfaceContainer = if (dark) surface.lighter(.075f) else Color(0xFFF4F6FB)
    val surfaceHigh = if (dark) surface.lighter(.115f) else Color(0xFFEFF2F8)
    val surfaceHighest = if (dark) surface.lighter(.16f) else Color(0xFFE8ECF4)

    val primary = if (dark) palette.primary.lighter(.30f) else palette.primary
    val primaryContainer = if (dark) palette.primary.darker(.58f) else palette.primary.lighter(.88f)
    val secondary = if (dark) palette.secondary.lighter(.42f) else palette.secondary
    val secondaryContainer = if (dark) palette.secondary.darker(.58f) else palette.secondary.lighter(.88f)
    val tertiary = if (dark) palette.tertiary.lighter(.20f) else palette.tertiary
    val tertiaryContainer = if (dark) palette.tertiary.darker(.60f) else palette.tertiary.lighter(.86f)

    base.copy(
        primary = primary,
        onPrimary = readableOn(primary),
        primaryContainer = primaryContainer,
        onPrimaryContainer = if (dark) Color(0xFFF2F6FF) else palette.primary.darker(.62f),
        secondary = secondary,
        onSecondary = readableOn(secondary),
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = if (dark) Color(0xFFE4F3FF) else palette.secondary.darker(.62f),
        tertiary = tertiary,
        onTertiary = readableOn(tertiary),
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = if (dark) Color(0xFFFFE2C4) else palette.tertiary.darker(.66f),
        background = background,
        onBackground = if (dark) Color(0xFFF2F1F7) else Color(0xFF191B22),
        surface = surface,
        onSurface = if (dark) Color(0xFFF2F1F7) else Color(0xFF191B22),
        surfaceVariant = if (dark) surface.lighter(.06f) else Color(0xFFEDEFF5),
        onSurfaceVariant = if (dark) Color(0xFFB9C6DE) else Color(0xFF5C5F6E),
        surfaceDim = if (dark) background.darker(.04f) else Color(0xFFE2E5EE),
        surfaceBright = if (dark) background.lighter(.22f) else Color.White,
        surfaceContainerLowest = if (dark) background.darker(.02f) else Color.White,
        surfaceContainerLow = surfaceLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHighest,
        outline = if (dark) Color(0xFF7E8496) else Color(0xFF7B8090),
        outlineVariant = if (dark) Color(0xFF2A3A57) else Color(0xFFD8DBE6),
        error = if (dark) Color(0xFFFFB4AB) else Color(0xFFB3261E),
        errorContainer = if (dark) Color(0xFF5C1A16) else Color(0xFFFFDAD6),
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
    TandemSpacing(pagePadding = 20.dp, pageGap = 14.dp, cardPadding = 19.dp)
}

internal fun tandemElevation(compact: Boolean) = if (compact) {
    TandemElevation(cardElevation = 1.dp, pressedElevation = 0.dp, glow = 4.dp, heroElevation = 3.dp, floatingElevation = 2.dp)
} else {
    TandemElevation(cardElevation = 2.dp, pressedElevation = 0.dp, glow = 9.dp, heroElevation = 7.dp, floatingElevation = 3.dp)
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

private fun backgroundColor(style: String, dark: Boolean, gradient: Boolean): Color = when {
    gradient -> Color(0xFF0D1728)
    dark && style == "PAPER" -> Color(0xFF1F1C17)
    dark && style == "DUSK" -> Color(0xFF16131F)
    dark -> Color(0xFF0B1220)
    style == "PAPER" -> Color(0xFFFAF7F0)
    style == "DUSK" -> Color(0xFFF0EEFA)
    else -> TandemPageGround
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
