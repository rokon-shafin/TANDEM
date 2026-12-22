package com.tandem.mobile.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.draw.scale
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.97f else 1f,
        animationSpec = tandemSnappySpring(),
        label = "cardPress"
    )

    val shadow by animateDpAsState(
        targetValue = if (pressed) elevation.pressedElevation else elevation.cardElevation,
        animationSpec = tween(TandemMotion.FAST),
        label = "cardElevation"
    )

    Card(
        onClick = onClick ?: {},
        enabled = onClick != null,
        modifier = modifier.scale(scale),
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
