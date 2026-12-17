package com.tandem.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.pow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ContextThemeWrapper
import com.tandem.mobile.R
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

data class TandemSpacing(val pagePadding: Dp, val pageGap: Dp, val cardPadding: Dp)

val LocalTandemAppearance = compositionLocalOf {
    TandemAppearance(TandemColorMode.SYSTEM, "OCEAN", "CLOUD", compact = false, reduceMotion = false, isDark = false)
}
val LocalTandemSpacing = compositionLocalOf { TandemSpacing(16.dp, 12.dp, 16.dp) }

@Composable
fun TandemTheme(settings: TandemSettings?, content: @Composable () -> Unit) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val appearance = remember(settings, systemDark) {
        resolveAppearance(settings?.theme, settings?.accent, settings?.background, settings?.compact ?: false, settings?.reduceMotion ?: false, systemDark)
    }
    val colors = remember(appearance) { tandemColorScheme(appearance) }
    val typography = remember {
        val base = Typography()
        fun androidx.compose.ui.text.TextStyle.scale(weight: FontWeight, spacing: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified) =
            copy(fontFamily = FontFamily.SansSerif, fontWeight = weight, letterSpacing = spacing)
        base.copy(
            displayLarge = base.displayLarge.scale(FontWeight.Bold, (-1).sp),
            displayMedium = base.displayMedium.scale(FontWeight.Bold, (-.65).sp),
            displaySmall = base.displaySmall.scale(FontWeight.Bold, (-.4).sp),
            headlineLarge = base.headlineLarge.scale(FontWeight.SemiBold, (-.55).sp),
            headlineMedium = base.headlineMedium.scale(FontWeight.SemiBold, (-.4).sp),
            headlineSmall = base.headlineSmall.scale(FontWeight.SemiBold, (-.25).sp),
            titleLarge = base.titleLarge.scale(FontWeight.SemiBold),
            titleMedium = base.titleMedium.scale(FontWeight.Medium),
            titleSmall = base.titleSmall.scale(FontWeight.Medium),
            bodyLarge = base.bodyLarge.scale(FontWeight.Normal),
            bodyMedium = base.bodyMedium.scale(FontWeight.Normal),
            bodySmall = base.bodySmall.scale(FontWeight.Normal),
            labelLarge = base.labelLarge.scale(FontWeight.Medium),
            labelMedium = base.labelMedium.scale(FontWeight.Medium),
            labelSmall = base.labelSmall.scale(FontWeight.Medium)
        )
    }
    val shapes = remember { Shapes(small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp), medium = androidx.compose.foundation.shape.RoundedCornerShape(18.dp), large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)) }
    val spacing = remember(appearance.compact) { tandemSpacing(appearance.compact) }
    CompositionLocalProvider(LocalTandemAppearance provides appearance, LocalTandemSpacing provides spacing) {
        MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes) {
            TandemSystemBars()
            content()
        }
    }
}

data class TandemSettings(val theme: String?, val accent: String?, val background: String?, val compact: Boolean, val reduceMotion: Boolean)

@Composable
fun TandemAppBackground(content: @Composable BoxScope.() -> Unit) {
    val appearance = LocalTandemAppearance.current
    val colors = MaterialTheme.colorScheme
    val gradient = remember(appearance.background, appearance.accent) { gradientBrush(appearance.background, appearance.accent) }
    val modifier = if (appearance.mode == TandemColorMode.GRADIENT) {
        Modifier.background(gradient)
    } else Modifier.background(colors.background)
    Box(modifier.fillMaxSize(), content = content)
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
            it.statusBarColor = colors.surface.toArgb()
            it.navigationBarColor = colors.surface.toArgb()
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

internal fun tandemColorScheme(appearance: TandemAppearance) = run {
    val dark = appearance.isDark
    val accent = when (appearance.accent) {
        "OCEAN" -> Color(0xFF1769E8)
        "SAGE" -> Color(0xFF557D5B)
        "GRAPHITE" -> if (dark) Color(0xFFBFCBD5) else Color(0xFF4D5963)
        else -> Color(0xFF7658D6)
    }
    val baseAccent = accent
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val background = backgroundColor(appearance.background, dark, appearance.mode == TandemColorMode.GRADIENT)
    val surface = if (appearance.mode == TandemColorMode.GRADIENT) Color(0xFF14213D) else if (dark) background.lighter(.045f) else Color(0xFFFFFFFF)
    val surfaceLow = if (dark) surface.lighter(.035f) else Color(0xFFFCFCFE)
    val surfaceContainer = if (dark) surface.lighter(.08f) else Color(0xFFF5F6FA)
    val surfaceHigh = if (dark) surface.lighter(.12f) else Color(0xFFF0F1F6)
    val surfaceHighest = if (dark) surface.lighter(.17f) else Color(0xFFE9EBF1)
    val surfaceVariant = if (dark) surface.lighter(.075f) else background.darker(.025f)
    val primary = if (dark && appearance.accent != "GRAPHITE") baseAccent.lighter(.18f) else baseAccent
    val primaryContainer = if (dark) primary.darker(.62f) else primary.lighter(.87f)
    val secondarySeed = when (appearance.accent) {
        "SAGE" -> Color(0xFF47775A)
        "VIOLET" -> Color(0xFF5266B5)
        "GRAPHITE" -> Color(0xFF596A78)
        else -> Color(0xFF087F9F)
    }
    val secondary = if (dark) secondarySeed.lighter(.46f) else secondarySeed
    val secondaryContainer = if (dark) secondarySeed.darker(.62f) else secondarySeed.lighter(.86f)
    val tertiary = if (dark) Color(0xFFFFB881) else Color(0xFF985620)
    val tertiaryContainer = if (dark) Color(0xFF57371E) else Color(0xFFFFE7D2)
    base.copy(
        primary = primary, onPrimary = readableOn(primary), primaryContainer = primaryContainer,
        onPrimaryContainer = if (dark) Color(0xFFF4F7FF) else Color(0xFF142644),
        secondary = secondary, onSecondary = readableOn(secondary),
        secondaryContainer = secondaryContainer, onSecondaryContainer = if (dark) Color(0xFFE4F3FF) else Color(0xFF17354A),
        tertiary = tertiary, onTertiary = if (dark) Color(0xFF351B00) else Color.White,
        tertiaryContainer = tertiaryContainer, onTertiaryContainer = if (dark) Color(0xFFFFE2C4) else Color(0xFF38200C),
        background = background, onBackground = if (dark) Color(0xFFF3F0FA) else Color(0xFF20212A),
        surface = surface, onSurface = if (dark) Color(0xFFF3F0FA) else Color(0xFF20212A),
        surfaceVariant = surfaceVariant, onSurfaceVariant = if (dark) Color(0xFFC4C0D2) else Color(0xFF626373),
        surfaceDim = if (dark) background.darker(.04f) else Color(0xFFE4E7EF),
        surfaceBright = if (dark) background.lighter(.22f) else Color.White,
        surfaceContainerLowest = if (dark) background.darker(.015f) else Color.White,
        surfaceContainerLow = surfaceLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHighest,
        outline = if (dark) Color(0xFF858FA1) else Color(0xFF838B9A),
        outlineVariant = if (dark) Color(0xFF484458) else Color(0xFFD9DAE4),
        error = if (dark) Color(0xFFFFB4AB) else Color(0xFFBA1A1A),
        errorContainer = if (dark) Color(0xFF601410) else Color(0xFFFFDAD6),
        onError = if (dark) Color(0xFF690005) else Color.White,
        onErrorContainer = if (dark) Color(0xFFFFDAD6) else Color(0xFF410002),
        inverseSurface = if (dark) Color(0xFFE8E1F1) else Color(0xFF30303A),
        inverseOnSurface = if (dark) Color(0xFF30303A) else Color(0xFFF5F0FA),
        inversePrimary = if (dark) Color(0xFF6849C8) else Color(0xFFD2C5FF),
        scrim = Color.Black.copy(alpha = .48f), surfaceTint = primary
    )
}

internal fun tandemSpacing(compact: Boolean) = if (compact) {
    TandemSpacing(pagePadding = 14.dp, pageGap = 10.dp, cardPadding = 14.dp)
} else {
    TandemSpacing(pagePadding = 20.dp, pageGap = 14.dp, cardPadding = 18.dp)
}

private fun readableOn(color: Color): Color {
    fun linear(channel: Float) = if (channel <= .04045f) channel / 12.92f else ((channel + .055f) / 1.055f).toDouble().pow(2.4).toFloat()
    val luminance = .2126f * linear(color.red) + .7152f * linear(color.green) + .0722f * linear(color.blue)
    return if (luminance > .179f) Color(0xFF20212A) else Color.White
}

private fun backgroundColor(style: String, dark: Boolean, gradient: Boolean): Color = when {
    gradient -> Color(0xFF0C1730)
    dark && style == "PAPER" -> Color(0xFF211E19)
    dark && style == "DUSK" -> Color(0xFF17141F)
    dark -> Color(0xFF191C25)
    style == "PAPER" -> Color(0xFFF8F5ED)
    style == "DUSK" -> Color(0xFFECEAF5)
    else -> Color(0xFFF4F5FA)
}

private fun gradientBrush(background: String, accent: String): Brush {
    val base = when (accent) {
        "SAGE" -> listOf(Color(0xFF214E3D), Color(0xFF315F62), Color(0xFF526B48))
        "VIOLET" -> listOf(Color(0xFF3D2B79), Color(0xFF33447F), Color(0xFF584483))
        "GRAPHITE" -> listOf(Color(0xFF233342), Color(0xFF3B4A59), Color(0xFF5D5145))
        else -> listOf(Color(0xFF0C438A), Color(0xFF126A9C), Color(0xFF15597C))
    }
    val stops = if (background == "PAPER") listOf(base.first(), base[1].copy(red = (base[1].red + .08f).coerceAtMost(1f)), base.last()) else base
    return Brush.linearGradient(stops)
}

private fun Color.lighter(amount: Float) = Color(
    red = red + (1f - red) * amount, green = green + (1f - green) * amount,
    blue = blue + (1f - blue) * amount, alpha = alpha
)
private fun Color.darker(amount: Float) = Color(red * (1f - amount), green * (1f - amount), blue * (1f - amount), alpha)

