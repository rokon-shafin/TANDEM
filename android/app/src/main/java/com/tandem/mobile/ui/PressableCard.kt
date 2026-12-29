package com.tandem.mobile.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * A card that responds to touch.
 *
 * <p>The preview card: 20dp corners, a 1dp hairline in the palette hair colour, the card fill,
 * and a very soft shadow. Pressing settles the card slightly and flattens its shadow with the
 * shared snappy spring, which gives the phone client the tactile feedback the web client gets
 * from hover states. When the user asked for reduced motion the card still responds, but through
 * colour rather than movement.
 */
@Composable
internal fun PressableCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val reduced = LocalTandemAppearance.current.reduceMotion
    val elevation = LocalTandemElevation.current
    if (onClick == null) {
        Card(
            modifier = modifier,
            shape = RoundedCornerShape(TandemRadii.card),
            colors = CardDefaults.cardColors(containerColor = containerColor),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = elevation.cardElevation),
            content = content
        )
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale = animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.97f else 1f,
        animationSpec = tandemSnappySpring(),
        label = "cardPress"
    )

    // Elevation switches with the press instead of animating: animating a
    // shadow elevation redraws the card's shadow on every animation frame.
    // The scale spring above carries the tactile feedback.
    val shadow = if (pressed) elevation.pressedElevation else elevation.cardElevation

    Card(
        onClick = onClick,
        modifier = modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
        shape = RoundedCornerShape(TandemRadii.card),
        colors = CardDefaults.cardColors(
            containerColor = if (pressed && reduced) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                containerColor
            }
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = shadow),
        interactionSource = interaction,
        content = content
    )
}
