package com.tandem.mobile.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Offset

/**
 * The motion language for the TANDEM phone client.
 *
 * <p>Every duration, curve and spring lives here so motion feels consistent across every screen,
 * and so the "reduce motion" accessibility setting can switch the whole app off in one place.
 *
 * <p>The vocabulary is deliberately small:
 *
 * - **fast** — direct manipulation feedback (press, ripple, toggle)
 * - **medium** — content that replaces something else (screen change, expand)
 * - **slow** — content that settles into place (entrance, count-up)
 * - **ambient** — continuous background motion (shimmer, breathing glow)
 */

/** Standard easing: quick out, gentle settle. */
internal val TandemEaseOut: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/** Emphasis easing for elements that should feel responsive but still land softly. */
internal val TandemEaseStandard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** A slow, cinematic ease used for the largest surfaces. */
internal val TandemEaseCinematic: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** A soft spring for surfaces that resize or reorder. */
internal fun tandemSpring() = spring<Float>(dampingRatio = 0.82f, stiffness = 380f)

/** A tighter spring for small elements that should feel immediate but not mechanical. */
internal fun tandemSnappySpring() = spring<Float>(dampingRatio = 0.68f, stiffness = 620f)

/** The bottom-sheet spring: fast and snappy, landing clean in about 340 ms with a touch of overshoot. */
internal fun tandemSheetSpring() = spring<Float>(dampingRatio = 0.78f, stiffness = 750f)

/** A bouncier spring for celebratory moments such as a badge being earned. */
internal fun tandemCelebrationSpring() = spring<Float>(dampingRatio = 0.52f, stiffness = 460f)

internal object TandemMotion {
    const val FAST = 130
    const val MEDIUM = 240
    const val SLOW = 380
    const val AMBIENT = 700
    /** Bottom-sheet popup entrance target; dismissals run 180-220 ms. */
    const val SHEET_ENTER = 340
    const val SHEET_EXIT = 200

    /**
     * Slide-and-fade used when a screen enters from the trailing edge.
     *
     * <p>The incoming screen travels a short distance and settles; the outgoing screen drifts the
     * other way and fades quickly so the movement reads as depth rather than a swap.
     */
    fun forward(): ContentTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(tween(MEDIUM, easing = TandemEaseOut)) { it / 5 } +
            fadeIn(tween(MEDIUM, easing = TandemEaseStandard)),
        initialContentExit = slideOutHorizontally(tween(MEDIUM, easing = TandemEaseStandard)) { -it / 10 } +
            fadeOut(tween(FAST))
    )

    /** Slide-and-fade used when a screen returns to the leading edge. */
    fun backward(): ContentTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(tween(MEDIUM, easing = TandemEaseOut)) { -it / 5 } +
            fadeIn(tween(MEDIUM, easing = TandemEaseStandard)),
        initialContentExit = slideOutHorizontally(tween(MEDIUM, easing = TandemEaseStandard)) { it / 10 } +
            fadeOut(tween(FAST))
    )

    /**
     * The entrance used for a screen that arrives without a direction, such as the first screen
     * after sign-in. It rises slightly instead of sliding, which reads as arrival rather than travel.
     */
    fun rise(): ContentTransform = ContentTransform(
        targetContentEnter = slideInVertically(tween(SLOW, easing = TandemEaseOut)) { it / 12 } +
            fadeIn(tween(MEDIUM, easing = TandemEaseStandard)),
        initialContentExit = fadeOut(tween(FAST))
    )

    /** Vertical expansion used for inline detail sections. */
    fun expand(): EnterTransition =
        expandVertically(tween(MEDIUM, easing = TandemEaseOut)) + fadeIn(tween(FAST))

    fun collapse(): ExitTransition =
        shrinkVertically(tween(MEDIUM, easing = TandemEaseStandard)) + fadeOut(tween(FAST))

    /** Scale-and-fade used for badges and counters that change value. */
    fun emphasis(): EnterTransition =
        scaleIn(initialScale = 0.82f, animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f)) +
            fadeIn(tween(FAST))

    fun emphasisOut(): ExitTransition =
        scaleOut(targetScale = 0.82f, animationSpec = tween(FAST)) + fadeOut(tween(FAST))

    /** The entrance used by a toast: it grows from its own centre and lifts into place. */
    fun toastEnter(): EnterTransition =
        scaleIn(initialScale = 0.88f, animationSpec = tandemSnappySpring()) +
            slideInVertically(tween(MEDIUM, easing = TandemEaseOut)) { it / 3 } +
            fadeIn(tween(FAST))

    fun toastExit(): ExitTransition =
        scaleOut(targetScale = 0.92f, animationSpec = tween(FAST)) +
            slideOutVertically(tween(FAST)) { it / 4 } +
            fadeOut(tween(FAST))
}

/** Horizontal offset for a left-to-right stagger, used by list and grid entrances. */
internal fun staggerOffset(index: Int, max: Int = 8): Float = (index.coerceAtMost(max)) * 26f

/**
 * Applies a subtle lift while a card is pressed.
 *
 * <p>Returns the original modifier untouched when the user asked for reduced motion, so the
 * accessibility setting disables the effect rather than just shortening it.
 */
@Composable
internal fun Modifier.pressLift(pressed: Boolean, reduced: Boolean = LocalTandemAppearance.current.reduceMotion): Modifier {
    if (reduced) return this
    val scale = if (pressed) 0.975f else 1f
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Fades and lifts content as it scrolls into place. */
@Composable
internal fun Modifier.revealModifier(visible: Boolean, reduced: Boolean = LocalTandemAppearance.current.reduceMotion): Modifier {
    if (reduced) return Modifier
    // Read in the draw phase (graphicsLayer) so animation frames redraw
    // instead of recomposing the revealed content every frame.
    val progress = animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(TandemMotion.SLOW, easing = TandemEaseOut),
        label = "reveal"
    )
    return Modifier.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 18f
    }
}

/**
 * A continuously moving sheen for surfaces that are still loading.
 *
 * <p>The highlight travels across the surface and fades out at the ends, so it reads as light
 * moving over the material rather than a bar sliding past.
 */
@Composable
internal fun shimmerBrush(
    enabled: Boolean,
    baseColor: Color,
    highlightColor: Color,
    reduced: Boolean = LocalTandemAppearance.current.reduceMotion
): Brush {
    if (!enabled || reduced) return Brush.verticalGradient(listOf(baseColor, baseColor))
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerProgress"
    )
    // The gradient is far wider than the surface so the sweep has a soft entry and exit.
    return Brush.linearGradient(
        colors = listOf(
            baseColor.copy(alpha = 0f),
            highlightColor.copy(alpha = 0.5f),
            baseColor.copy(alpha = 0f)
        ),
        start = Offset(progress * 2400f - 1200f, 0f),
        end = Offset(progress * 2400f - 200f, 0f)
    )
}

/**
 * A gentle breathing glow for a hero surface.
 *
 * <p>Used sparingly on the single most important element of a screen so it draws the eye without
 * turning into decoration.
 */
@Composable
internal fun Modifier.breathingGlow(
    enabled: Boolean,
    reduced: Boolean = LocalTandemAppearance.current.reduceMotion
): Modifier {
    if (!enabled || reduced) return this
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "breathe")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(TandemMotion.AMBIENT * 2, easing = TandemEaseStandard),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathePulse"
    )
    return this.graphicsLayer { alpha = pulse }
}

/**
 * A colour that shifts between two tones as a value changes.
 *
 * <p>Used for progress indicators so a ring that is nearly full reads differently from one that
 * is nearly empty, without needing a second colour scheme.
 */
internal fun blendTone(from: Color, to: Color, progress: Float): Color =
    lerp(from, to, progress.coerceIn(0f, 1f))
