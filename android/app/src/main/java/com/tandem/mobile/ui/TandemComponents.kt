package com.tandem.mobile.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The shared surfaces of the app.
 *
 * <p>Every screen is built from these five pieces — a hero, a panel, a tile, a row and a chip — so
 * the interface reads as one designed product rather than a collection of unrelated screens.
 */

/**
 * The hero surface: the one element on a screen that carries the most weight.
 *
 * <p>The mockup draws the screen header as a full-bleed vertical gradient running from a deep
 * sea blue at the top to a bright sky blue at the bottom, with white type over it. The gradient
 * comes from the active palette so it still changes character with the accent colour.
 */
@Composable
internal fun TandemHero(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = TandemPalettes[LocalTandemAppearance.current.accent] ?: TandemPalettes.getValue("OCEAN")
    val isDark = LocalTandemAppearance.current.isDark

    val brush = remember(palette.primary, isDark) {
        Brush.linearGradient(
            colors = listOf(
                palette.gradient[0],
                palette.gradient[1],
                palette.gradient[2]
            ),
            start = androidx.compose.ui.geometry.Offset(0f, 0f),
            end = androidx.compose.ui.geometry.Offset(0f, 1400f)
        )
    }

    Box(
        modifier
            .clip(shape)
            .background(brush)
    ) {
        // Preview hero carries soft light discs bleeding off the top corner.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(150.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = .10f))
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 46.dp, end = 58.dp)
                .size(72.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = .12f))
        )
        Column(Modifier.padding(horizontal = 20.dp, vertical = 22.dp), content = content)
    }
}

/**
 * The dark stat tile that sits inside a coloured header.
 *
 * <p>In the mockup these read as solid navy blocks against the bright header gradient. The value
 * uses the sky accent so it stays legible on the dark fill.
 */
@Composable
internal fun TandemHeaderTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(TandemDeepNavy.copy(alpha = .92f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = .72f)
        )
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

/**
 * The gradient title block that opens a module screen.
 *
 * <p>The mockup gives every module a coloured header band running from a deep tone at the top
 * to a bright one at the bottom, with the screen name and a count in white over it.
 */
@Composable
internal fun TandemPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: String? = null,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    val palette = TandemPalettes[LocalTandemAppearance.current.accent] ?: TandemPalettes.getValue("OCEAN")
    val brush = remember(palette.primary) {
        Brush.verticalGradient(listOf(palette.gradient[0], palette.gradient[1], palette.gradient[2]))
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(brush)
            .padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                subtitle?.takeIf(String::isNotBlank)?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = .82f)
                    )
                }
            }
            trailing?.takeIf(String::isNotBlank)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
        content()
    }
}

/**
 * The standard content panel.
 *
 * <p>It carries a soft border rather than a hard outline, and lifts slightly off the page.
 */
@Composable
internal fun TandemPanel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    shape: Shape = RoundedCornerShape(20.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val elevation = LocalTandemElevation.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) .985f else 1f,
        animationSpec = tandemSnappySpring(),
        label = "panelPress"
    )

    Card(
        onClick = onClick ?: {},
        enabled = onClick != null,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            shadowElevation = elevation.cardElevation.toPx()
            this.shape = shape
            clip = false
        },
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        interactionSource = interaction,
        content = content
    )
}

/**
 * A section heading with an optional trailing action.
 *
 * <p>The label is letter-spaced so it reads as a section marker rather than as another heading.
 */
@Composable
internal fun TandemSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        action?.invoke(this)
    }
}

/**
 * A metric tile.
 *
 * <p>The value uses the animated count so a number rolling up to its value is the first thing the
 * eye catches.
 */
@Composable
internal fun TandemTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    shape: Shape = RoundedCornerShape(16.dp)
) {
    Column(
        modifier
            .clip(shape)
            .background(containerColor)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            icon?.let {
                Icon(it, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

/**
 * A row that reads as a list item.
 *
 * <p>Pressing it tints the row rather than moving it, which keeps long lists calm.
 */
@Composable
internal fun TandemRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    shape: Shape = RoundedCornerShape(16.dp),
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tint by animateColorAsState(
        targetValue = if (pressed) MaterialTheme.colorScheme.surfaceContainerHigh else containerColor,
        animationSpec = tween(TandemMotion.FAST),
        label = "rowTint"
    )
    Row(
        modifier
            .clip(shape)
            .background(tint)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * A small status pill.
 *
 * <p>The colour is derived from the label so a status keeps the same meaning everywhere it
 * appears.
 */
@Composable
internal fun TandemChip(
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    filled: Boolean = false
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .clip(shape)
            .background(if (filled) tint else tint.copy(alpha = .12f))
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (filled) MaterialTheme.colorScheme.onPrimary else tint
        )
    }
}

/**
 * A circular icon button that shows a soft halo while it is pressed.
 */
@Composable
internal fun TandemIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    size: Dp = 40.dp
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) .88f else 1f,
        animationSpec = tandemSnappySpring(),
        label = "iconPress"
    )
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(50))
            .background(
                if (pressed) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .7f)
                else Color.Transparent
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(size * .52f))
    }
}
