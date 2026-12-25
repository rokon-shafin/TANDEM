package com.tandem.mobile.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The shared surfaces of the app, matching the preview's structure.
 *
 * <p>Every screen is built from these pieces — a gradient hero with light discs, a navy stat
 * card, 20dp hairline cards, pill chips, a segmented track, section heads and labels, list rows
 * with tinted icon tiles, an empty state, and the floating FAB / pill nav — so the interface
 * reads as one designed product rather than a collection of unrelated screens. Colours always
 * come from the active palette's surface tokens or the Material scheme, never a fixed white
 * surface, so every piece follows the palette in light and dark.
 */

/**
 * The hero gradient: the preview's `linear-gradient(150deg, g1 0%, g2 58%, g3 115%)`.
 *
 * <p>The third stop sits past the end of the band, so the colour at the bottom edge is the
 * interpolation between g2 and g3 rather than full g3.
 */
@Composable
internal fun rememberTandemHeroBrush(): Brush {
    val palette = tandemPaletteFor(LocalTandemAppearance.current.accent)
    return remember(palette) {
        Brush.linearGradient(
            0f to palette.gradient[0],
            .58f to palette.gradient[1],
            1f to lerp(palette.gradient[1], palette.gradient[2], .74f),
            start = Offset(0f, 0f),
            end = Offset(700f, 1200f)
        )
    }
}

/** The FAB gradient: the preview's `linear-gradient(140deg, g3, g2 55%, g1)`. */
@Composable
internal fun rememberTandemFabBrush(): Brush {
    val palette = tandemPaletteFor(LocalTandemAppearance.current.accent)
    return remember(palette) {
        Brush.linearGradient(
            0f to palette.gradient[2],
            .55f to palette.gradient[1],
            1f to palette.gradient[0],
            start = Offset(0f, 0f),
            end = Offset(160f, 190f)
        )
    }
}

/**
 * The soft light discs bleeding off the hero's top corner.
 *
 * <p>Two concentric rings (260dp and 170dp, white at 22% and 16%) centred just inside the top
 * end corner, with a radial wash inside the smaller ring. Drawn on a canvas so the rings can
 * run past the hero's bounds and be clipped by its shape — no negative padding anywhere.
 */
@Composable
internal fun TandemHeroDiscs(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val center = Offset(size.width - 40.dp.toPx(), 10.dp.toPx())
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = .10f), Color.White.copy(alpha = 0f)),
                center = center,
                radius = 85.dp.toPx()
            ),
            radius = 85.dp.toPx(),
            center = center
        )
        drawCircle(
            color = Color.White,
            radius = 130.dp.toPx(),
            center = center,
            alpha = .18f,
            style = Stroke(width = 1.5.dp.toPx())
        )
        drawCircle(
            color = Color.White,
            radius = 85.dp.toPx(),
            center = center,
            alpha = .16f,
            style = Stroke(width = 1.5.dp.toPx())
        )
    }
}

/**
 * The hero surface: the one element on a screen that carries the most weight.
 *
 * <p>A full-bleed palette gradient with the light discs in the top corner, white type over it,
 * and 28dp corners along the bottom edge.
 */
@Composable
internal fun TandemHero(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(bottomStart = TandemRadii.hero, bottomEnd = TandemRadii.hero),
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier
            .clip(shape)
            .background(rememberTandemHeroBrush())
    ) {
        TandemHeroDiscs()
        // Top reserve: status bar + the overlaid frosted action row (42dp) that
        // WorkspaceScreen draws inside the hero, preview-style. Hero content
        // starts below the actions, never underneath them.
        val heroTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 62.dp
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = heroTop, bottom = 22.dp), content = content)
    }
}

/**
 * The frosted avatar tile in the hero's top row: 44dp, 15dp corners, translucent white fill
 * with a brighter hairline, and the initial set heavy.
 */
@Composable
internal fun TandemHeroAvatar(
    initial: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .size(44.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(Color.White.copy(alpha = .20f))
            .border(1.5.dp, Color.White.copy(alpha = .45f), RoundedCornerShape(15.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initial.take(1).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White
        )
    }
}

/**
 * The navy stat card that overlaps the hero: deep palette navy, 24dp corners, a letter-spaced
 * label, one large number with an optional sky-toned suffix (the preview's percentage), a muted
 * sub-line, and room below for mini tiles or a progress bar.
 */
@Composable
internal fun TandemStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueSuffix: String? = null,
    sublabel: String? = null,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    val tokens = rememberTandemSurfaceTokens()
    val palette = tandemPaletteFor(LocalTandemAppearance.current.accent)
    Column(
        modifier
            .shadow(LocalTandemElevation.current.heroElevation, RoundedCornerShape(TandemRadii.statCard))
            .clip(RoundedCornerShape(TandemRadii.statCard))
            .background(tokens.navy)
            .padding(horizontal = 19.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp,
                color = Color.White.copy(alpha = .62f)
            )
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        value,
                        style = MaterialTheme.typography.displayLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    valueSuffix?.takeIf(String::isNotBlank)?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.secondary
                        )
                    }
                }
                sublabel?.takeIf(String::isNotBlank)?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = .78f),
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
        }
        content()
    }
}

/**
 * The mini stat tile that sits inside the hero or the navy stat card.
 *
 * <p>The preview draws these as glass blocks — translucent white fill, faint white hairline,
 * 15dp corners — with a small muted label over a heavy value in the caller's accent.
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
            .clip(RoundedCornerShape(TandemRadii.statMini))
            .background(Color.White.copy(alpha = .09f))
            .border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(TandemRadii.statMini))
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = .4.sp,
            color = Color.White.copy(alpha = .65f)
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = accent
        )
    }
}

/**
 * The gradient title block that opens a module screen.
 *
 * <p>The same hero gradient and light discs as [TandemHero], with the screen name and subtitle
 * in white and the trailing count set in a frosted pill.
 */
@Composable
internal fun TandemPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: String? = null,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = TandemRadii.hero, bottomEnd = TandemRadii.hero))
            .background(rememberTandemHeroBrush())
    ) {
        TandemHeroDiscs()
        val heroTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 62.dp
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = heroTop, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    subtitle?.takeIf(String::isNotBlank)?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = .88f)
                        )
                    }
                }
                trailing?.takeIf(String::isNotBlank)?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(TandemRadii.pill))
                            .background(Color.White.copy(alpha = .18f))
                            .border(1.dp, Color.White.copy(alpha = .30f), RoundedCornerShape(TandemRadii.pill))
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
            content()
        }
    }
}

/**
 * The standard content panel: a 20dp card on the palette card colour with a 1dp hairline and a
 * soft shadow, settling slightly under the finger when it is clickable.
 */
@Composable
internal fun TandemPanel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    shape: Shape = RoundedCornerShape(TandemRadii.card),
    content: @Composable ColumnScope.() -> Unit
) {
    val elevation = LocalTandemElevation.current
    val reduceMotion = LocalTandemAppearance.current.reduceMotion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) .985f else 1f,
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
 * A section heading with an optional trailing action: the preview's 17px heavy title over a
 * muted sub-line, with the action (a count pill, a "See all") at the end of the row.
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
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        action?.invoke(this)
    }
}

/**
 * The small uppercase group label above a card group: 11px, extra-bold, tracked out to 0.12em
 * in the faint tone.
 */
@Composable
internal fun TandemSectionLabel(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.32.sp,
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke(this)
    }
}

/** The count pill beside a section title: primary text on the primary-soft fill. */
@Composable
internal fun TandemCountPill(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .clip(RoundedCornerShape(TandemRadii.pill))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

/**
 * A tinted icon tile: the rounded square that leads list rows and hub cards, with the icon in
 * the accent over a soft wash of the same colour.
 */
@Composable
internal fun TandemIconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = tint.copy(alpha = .13f),
    size: Dp = 38.dp
) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(TandemRadii.iconTile))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * .5f))
    }
}

/**
 * A metric tile on the page ground: tinted icon tile, letter-spaced muted label, heavy value —
 * the preview's hub card in miniature.
 */
@Composable
internal fun TandemTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    shape: Shape = RoundedCornerShape(TandemRadii.row)
) {
    Column(
        modifier
            .clip(shape)
            .background(containerColor)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        icon?.let { TandemIconTile(it, tint = accent, size = 36.dp) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.05.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * A standalone row card: 18dp corners, hairline border, card fill. Pressing it tints the row
 * rather than moving it, which keeps long lists calm.
 */
@Composable
internal fun TandemRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    shape: Shape = RoundedCornerShape(TandemRadii.row),
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // Read in drawBehind so the press tint animates without recomposing
    // the row's content on every frame.
    val tint = animateColorAsState(
        targetValue = if (pressed) MaterialTheme.colorScheme.background else containerColor,
        animationSpec = tween(TandemMotion.FAST),
        label = "rowTint"
    )
    Row(
        modifier
            .clip(shape)
            .drawBehind { drawRect(tint.value) }
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * The grouped-list card: one 20dp hairline card whose rows are divided by hairlines, the way
 * the preview groups settings and module rows.
 */
@Composable
internal fun TandemGroupCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(TandemRadii.card))
            .background(containerColor)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(TandemRadii.card)),
        content = content
    )
}

/**
 * One row inside a [TandemGroupCard]: tinted icon tile, heavy title over a muted sub-line, and
 * a trailing slot for a chevron, value or switch. Set [showDivider] on every row but the last.
 */
@Composable
internal fun TandemListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    showDivider: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tint = animateColorAsState(
        targetValue = if (pressed) MaterialTheme.colorScheme.background else Color.Transparent,
        animationSpec = tween(TandemMotion.FAST),
        label = "listRowTint"
    )
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .drawBehind { drawRect(tint.value) }
                .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier)
                .heightIn(min = 58.dp)
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            icon?.let { TandemIconTile(it, tint = iconTint, size = 37.dp) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                subtitle?.takeIf(String::isNotBlank)?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            trailing?.invoke(this)
        }
        if (showDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
    }
}

/**
 * A small status pill. Unfilled it is a soft wash of the tint with the tint as text; filled it
 * carries the tint solid with the readable foreground on top.
 */
@Composable
internal fun TandemChip(
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    filled: Boolean = false
) {
    val shape = RoundedCornerShape(TandemRadii.pill)
    Row(
        modifier
            .clip(shape)
            .background(if (filled) tint else tint.copy(alpha = .12f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
            color = if (filled) MaterialTheme.colorScheme.onPrimary else tint
        )
    }
}

/**
 * The preview's filter chip: card fill and hairline with muted text, flipping to ink fill with
 * ground text — and a slight swell — when selected.
 */
@Composable
internal fun TandemFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val reduceMotion = LocalTandemAppearance.current.reduceMotion
    val container by animateColorAsState(
        targetValue = if (selected) colors.onSurface else colors.surface,
        animationSpec = tween(TandemMotion.FAST),
        label = "filterChipContainer"
    )
    val content by animateColorAsState(
        targetValue = if (selected) colors.background else colors.onSurfaceVariant,
        animationSpec = tween(TandemMotion.FAST),
        label = "filterChipContent"
    )
    val scale by animateFloatAsState(
        targetValue = if (selected && !reduceMotion) 1.04f else 1f,
        animationSpec = tandemSnappySpring(),
        label = "filterChipScale"
    )
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(TandemRadii.pill))
            .background(container)
            .border(
                1.dp,
                if (selected) colors.onSurface else colors.outlineVariant,
                RoundedCornerShape(TandemRadii.pill)
            )
            .clickable(onClick = onClick)
            .heightIn(min = 38.dp)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
            color = content
        )
    }
}

/**
 * The small square-cornered tag chip that sits in a row's meta line: 8dp corners, soft tint
 * fill, extra-bold 10.5px text.
 */
@Composable
internal fun TandemTagChip(
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = .2.sp,
        color = tint,
        modifier = modifier
            .clip(RoundedCornerShape(TandemRadii.tag))
            .background(tint.copy(alpha = .12f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

/**
 * The segmented control: a chip-coloured track with a hairline and 16dp corners, the selected
 * segment lifted onto the card colour with primary text — the preview's calendar switcher.
 */
@Composable
internal fun TandemSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .clip(RoundedCornerShape(TandemRadii.segmented))
            .background(colors.surfaceVariant)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(TandemRadii.segmented))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { index, option ->
            key(index) {
            val selected = index == selectedIndex
            val container by animateColorAsState(
                targetValue = if (selected) colors.surface else Color.Transparent,
                animationSpec = tween(TandemMotion.FAST),
                label = "segmentContainer"
            )
            val content by animateColorAsState(
                targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
                animationSpec = tween(TandemMotion.FAST),
                label = "segmentContent"
            )
            Box(
                Modifier
                    .weight(1f)
                    .then(
                        if (selected) {
                            Modifier.shadow(3.dp, RoundedCornerShape(TandemRadii.segment))
                        } else {
                            Modifier
                        }
                    )
                    .clip(RoundedCornerShape(TandemRadii.segment))
                    .background(container)
                    .clickable { onSelect(index) }
                    .heightIn(min = 42.dp)
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    option,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.sp,
                    color = content,
                    textAlign = TextAlign.Center
                )
            }
            }
        }
    }
}

/**
 * The empty state: centred, a heavy title over a muted explanation, with an optional tinted
 * icon tile above and an optional action below.
 */
@Composable
internal fun TandemEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon?.let {
            TandemIconTile(it, size = 52.dp)
            Box(Modifier.height(4.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        message?.takeIf(String::isNotBlank)?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        action?.let {
            Box(Modifier.height(6.dp))
            it()
        }
    }
}

/**
 * A rounded-square icon button on the chip fill with a hairline — the preview's sheet close and
 * calendar arrow buttons. It settles under the finger with a soft halo of the primary-soft fill.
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
    val reduceMotion = LocalTandemAppearance.current.reduceMotion
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) .9f else 1f,
        animationSpec = tandemSnappySpring(),
        label = "iconPress"
    )
    val shape = RoundedCornerShape(TandemRadii.iconButton)
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                if (pressed) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(size * .48f))
    }
}

/**
 * The floating action button: 58dp with 20dp corners on the palette gradient, a primary-tinted
 * shadow, and a firm settle when pressed.
 */
@Composable
internal fun TandemFab(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = tandemPaletteFor(LocalTandemAppearance.current.accent)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = LocalTandemAppearance.current.reduceMotion
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) .9f else 1f,
        animationSpec = tandemSnappySpring(),
        label = "fabPress"
    )
    val shape = RoundedCornerShape(TandemRadii.fab)
    Box(
        modifier
            .size(58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                LocalTandemElevation.current.floatingElevation + 4.dp,
                shape,
                spotColor = palette.primary.copy(alpha = .48f)
            )
            .clip(shape)
            .background(rememberTandemFabBrush())
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

/**
 * The floating pill nav bar: translucent palette nav fill, hairline border, 28dp corners and a
 * deep soft shadow. Place [TandemNavItem]s inside with `Modifier.weight(1f)`.
 */
@Composable
internal fun TandemBottomNavBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val tokens = rememberTandemSurfaceTokens()
    Row(
        modifier
            .shadow(LocalTandemElevation.current.floatingElevation, RoundedCornerShape(TandemRadii.nav))
            .clip(RoundedCornerShape(TandemRadii.nav))
            .background(tokens.nav)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(TandemRadii.nav))
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * One destination in the pill nav: the selected item sits on a primary-soft pill with primary
 * icon and label, lifted slightly; the rest rest in the faint tone.
 */
@Composable
internal fun TandemNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val reduceMotion = LocalTandemAppearance.current.reduceMotion
    val container by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else Color.Transparent,
        animationSpec = tween(TandemMotion.FAST),
        label = "navPill"
    )
    val content by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.outline,
        animationSpec = tween(TandemMotion.FAST),
        label = "navContent"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected && !reduceMotion) 1.16f else 1f,
        animationSpec = tandemSnappySpring(),
        label = "navIcon"
    )
    Column(
        modifier
            .clip(RoundedCornerShape(TandemRadii.navPill))
            .background(container)
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = content,
            modifier = Modifier
                .size(21.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                    translationY = if (selected && !reduceMotion) -2.dp.toPx() else 0f
                }
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.sp,
            color = content,
            textAlign = TextAlign.Center
        )
    }
}
