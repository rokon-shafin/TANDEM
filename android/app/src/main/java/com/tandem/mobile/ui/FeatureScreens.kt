package com.tandem.mobile.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tandem.mobile.data.AttachmentDto
import com.tandem.mobile.data.AchievementSummaryDto
import com.tandem.mobile.data.CalendarDayDto
import com.tandem.mobile.data.CalendarMonthDto
import com.tandem.mobile.data.ChallengeDto
import com.tandem.mobile.data.JournalEntryDto
import com.tandem.mobile.data.KnowledgeItemDto
import com.tandem.mobile.data.LearningPathDto
import com.tandem.mobile.data.QuickCaptureItemDto
import com.tandem.mobile.data.StudyPageRevisionDto
import com.tandem.mobile.data.TimeTrackerDto
import com.tandem.mobile.data.WeeklyPlanDto
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Screens for the workspace modules that the web application exposes but the phone client used to
 * hide: journal, knowledge, time tracking, quick capture, weekly plan, learning paths,
 * achievements, challenges, the calendar month view and the study notebook.
 *
 * Each screen is self-contained and reads its data from [AppState], writing changes back through
 * [AppViewModel]. Shared building blocks live here too so the new screens match the existing ones.
 */

// ---- shared building blocks -------------------------------------------------------

@Composable
internal fun FeatureCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        // The mockup keeps cards flat on the page with only a hairline to separate them.
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = content
    )
}

@Composable
internal fun FeaturePage(content: @Composable ColumnScope.() -> Unit) {
    val spacing = LocalTandemSpacing.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(start = spacing.pagePadding, end = spacing.pagePadding, bottom = spacing.pagePadding),
        verticalArrangement = Arrangement.spacedBy(spacing.pageGap),
        content = content
    )
}

/**
 * Staggers the entrance of a list of cards.
 *
 * <p>Each item fades and lifts in slightly after the one above it, which reads as the page
 * assembling itself. The stagger is capped so long lists do not take an age to settle, and the
 * whole effect is skipped when the user asked for reduced motion.
 */
@Composable
internal fun StaggeredReveal(
    index: Int,
    content: @Composable () -> Unit
) {
    val reduced = LocalTandemAppearance.current.reduceMotion
    // Only the first screenful animates. Animating every row of a long
    // scrolling column keeps dozens of graphics layers alive at once.
    if (reduced || index > 6) {
        content()
        return
    }
    val visible = remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(Unit) { visible.value = true }
    // Keep the animation as a State and read it inside graphicsLayer, so each
    // frame only redraws this card instead of recomposing it (and, with a
    // scrolling Column, every other card animating at the same time).
    val progress = animateFloatAsState(
        targetValue = if (visible.value) 1f else 0f,
        animationSpec = tween(
            durationMillis = TandemMotion.MEDIUM,
            delayMillis = (index.coerceAtMost(6)) * 45,
            easing = TandemEaseOut
        ),
        label = "stagger"
    )
    Box(
        Modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 22f
        }
    ) { content() }
}

@Composable
internal fun FeatureHeading(title: String, subtitle: String? = null) {
    // Preview plain appbar on the page ground (see TandemPageHeader).
    TandemPageHeader(title = title, subtitle = subtitle)
}

@Composable
internal fun FeatureEmpty(message: String) {
    FeatureCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
            Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** A label/value pair used across the new screens. */
@Composable
internal fun FeatureStat(label: String, value: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    FeatureCard(modifier) {
        Column(Modifier.padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * A number that counts up to its value when it first appears.
 *
 * <p>Short counts roll quickly; long ones ease in so the eye can follow the change. Values that
 * are not plain numbers (a date, a label) are shown as they are.
 */
@Composable
internal fun AnimatedCount(value: Long, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle) {
    val reduced = LocalTandemAppearance.current.reduceMotion
    val target = value.toFloat()
    var started by remember(value) { mutableStateOf(false) }
    LaunchedEffect(value) { started = true }
    // Without reduced motion the number rolls up from zero once it first appears.
    val animated by animateFloatAsState(
        targetValue = if (started) target else 0f,
        animationSpec = tween(
            durationMillis = if (reduced) 0 else TandemMotion.SLOW + (target.toInt().coerceAtMost(40) * 8),
            easing = TandemEaseOut
        ),
        label = "count"
    )
    val display = if (reduced) target.toLong() else animated.toLong()
    Text(display.toString(), modifier, style = style)
}

/** A tappable chip row used for filters and status pickers. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun FeatureChipRow(
    options: List<String>,
    selected: String,
    labelFor: (String) -> String = { it },
    onSelect: (String) -> Unit
) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(labelFor(option)) }
            )
        }
    }
}

// DateTimeFormatter.ofPattern is comparatively expensive and these helpers run
// for every row on every recomposition; cache one formatter per pattern+locale.
// Formatters are immutable and thread-safe, so sharing them is safe.
private val formatterCache = java.util.concurrent.ConcurrentHashMap<String, DateTimeFormatter>()

private fun cachedFormatter(pattern: String): DateTimeFormatter {
    val locale = Locale.getDefault()
    return formatterCache.getOrPut(pattern + "|" + locale.toLanguageTag()) {
        DateTimeFormatter.ofPattern(pattern, locale)
    }
}

private fun formatDate(value: String?): String = runCatching {
    LocalDate.parse(value).format(cachedFormatter("EEE d MMM"))
}.getOrDefault(value.orEmpty())

private fun formatClock(value: String?): String = runCatching {
    LocalTime.parse(value).format(cachedFormatter("h:mm a"))
}.getOrDefault(value.orEmpty())

private fun formatDuration(seconds: Long): String {
    val total = seconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val secs = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, secs) else "%02d:%02d".format(minutes, secs)
}


// ---- preview layout building blocks -------------------------------------------------
// Structure mirrors the approved preview: gradient hero with a kicker, navy KPI
// tiles, uppercase section labels, tag chips, gradient progress and a dashed
// add button. Colours come from the active palette / colour scheme so both
// light and dark modes stay correct; no surface is hardcoded white.

// Status/accent tones from the active theme, never fixed Ocean/Violet hex:
// sky = secondary, indigo = primary, mint = tertiary (info teal),
// amber = now/due-soon token, ember = danger token.
private val PreviewSky: Color @Composable get() = MaterialTheme.colorScheme.secondary
private val PreviewIndigo: Color @Composable get() = MaterialTheme.colorScheme.primary
private val PreviewMint: Color @Composable get() = MaterialTheme.colorScheme.tertiary
private val PreviewAmber: Color @Composable get() = rememberTandemSurfaceTokens().amberText
private val PreviewEmber: Color @Composable get() = MaterialTheme.colorScheme.error

/** Widens a hero past the page padding without negative padding (see FeatureHeading). */
@Composable
private fun Modifier.widenToPageEdge(): Modifier {
    val pagePadding = LocalTandemSpacing.current.pagePadding
    return this.layout { measurable, constraints ->
        val extra = pagePadding.roundToPx() * 2
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = constraints.maxWidth + extra,
                maxWidth = constraints.maxWidth + extra
            )
        )
        layout(constraints.maxWidth, placeable.height) {
            placeable.place(-extra / 2, 0)
        }
    }
}

@Composable
private fun previewGradient(): Brush {
    val palette = TandemPalettes[LocalTandemAppearance.current.accent]
        ?: TandemPalettes.getValue("OCEAN")
    // Same brush instance across recompositions instead of a fresh gradient
    // (and fresh shader) for every card, cell and hero on every frame.
    return remember(palette) { Brush.verticalGradient(palette.gradient) }
}

/** Preview plain appbar heading: kicker, title, subtitle, optional trailing pill. */
@Composable
private fun FeatureHero(
    kicker: String,
    title: String,
    subtitle: String,
    trailingLabel: String? = null,
    onTrailing: (() -> Unit)? = null
) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Spacer(Modifier.height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 10.dp))
        Row(
            Modifier.fillMaxWidth().padding(end = 150.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                kicker.uppercase(Locale.getDefault()),
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = .96.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Text(
            title,
            Modifier.padding(end = 150.dp),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                subtitle,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (trailingLabel != null && onTrailing != null) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable { onTrailing() }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        trailingLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

/** Uppercase section label with an optional trailing count, as in the preview. */
@Composable
private fun SectionLabel(text: String, count: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text.uppercase(Locale.getDefault()),
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.3.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        count?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** Navy KPI tile: icon, big value, uppercase label. Value is always real data. */
@Composable
private fun KpiTile(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier) {
    val palette = TandemPalettes[LocalTandemAppearance.current.accent]
        ?: TandemPalettes.getValue("OCEAN")
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(palette.gradient.first())
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, null, tint = PreviewSky, modifier = Modifier.size(17.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            label.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.7.sp,
            color = Color.White.copy(alpha = 0.62f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TagChip(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun IconTile(icon: ImageVector, color: Color, size: androidx.compose.ui.unit.Dp = 42.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
    }
}

/** Gradient progress bar on a muted track, as in the preview. */
@Composable
private fun PreviewProgress(fraction: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(MaterialTheme.colorScheme.primary, PreviewSky, MaterialTheme.colorScheme.tertiary)
                    )
                )
        )
    }
}

/** Dashed-outline add button (solid hairline approximation) on a soft tint. */
@Composable
private fun PreviewAddButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(17.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** Centred empty state with a bold headline, as in the preview. */
@Composable
private fun PreviewEmpty(title: String, message: String) {
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun prettyEnum(value: String?): String =
    value?.lowercase()?.replace('_', ' ')?.replaceFirstChar { it.uppercase() } ?: ""

private fun formatMinutesShort(minutes: Long): String {
    val total = minutes.coerceAtLeast(0)
    val hours = total / 60
    val mins = total % 60
    return if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
}


// ---- journal ------------------------------------------------------------------------

@Composable
internal fun JournalScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit) = FeaturePage {
    FeatureHero(
        kicker = "Private",
        title = "Journal",
        subtitle = "Yours only — never shared with the workspace unless you say so."
    )
    val entries = state.journalEntries
    val thisMonth = LocalDate.now().toString().take(7)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        KpiTile(Icons.Default.MenuBook, entries.size.toString(), "Entries", Modifier.weight(1f))
        KpiTile(Icons.Default.Lock, entries.count { it.hiddenFromMembers }.toString(), "Private", Modifier.weight(1f))
        KpiTile(
            Icons.Default.CalendarMonth,
            entries.count { it.date.take(7) == thisMonth }.toString(),
            "This month",
            Modifier.weight(1f)
        )
    }
    TagChip("Private by default · locked to your account", PreviewIndigo)
    SectionLabel("Entries", if (entries.isEmpty()) null else entries.size.toString())
    if (entries.isEmpty()) {
        PreviewEmpty("No entries yet", "Capture a thought to get started.")
    } else {
        entries.forEachIndexed { index, entry ->
            StaggeredReveal(index) { JournalEntryCard(entry, vm) }
        }
    }
    PreviewAddButton("Write tonight's entry", onAdd)
}

@Composable
private fun JournalEntryCard(entry: JournalEntryDto, vm: AppViewModel) {
    var expanded by rememberSaveable(entry.id) { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        formatDate(entry.date).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(entry.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                entry.mood?.let { TagChip(prettyEnum(it), PreviewMint) }
                if (entry.canEdit) {
                    IconButton(onClick = { editing = true }) { Icon(Icons.Default.MenuBook, "Edit entry") }
                }
            }
            if (entry.hiddenFromMembers) TagChip("Private", PreviewIndigo)
            AnimatedVisibility(
                visible = expanded,
                enter = TandemMotion.expand(),
                exit = TandemMotion.collapse()
            ) {
                Text(entry.content, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            if (!expanded && entry.content.isNotBlank()) {
                Text(
                    entry.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Collapse" else "Read") }
                if (entry.canEdit) {
                    TextButton(onClick = { vm.setJournalVisibility(entry.id, !entry.hiddenFromMembers) }) {
                        Text(if (entry.hiddenFromMembers) "Share with members" else "Make private")
                    }
                }
            }
        }
    }
    if (editing) {
        JournalEditorDialog(
            initialTitle = entry.title,
            initialContent = entry.content,
            initialDate = entry.date,
            initialMood = entry.mood,
            onDismiss = { editing = false },
            onSave = { date, title, content, mood ->
                vm.updateJournalEntry(entry.id, date, title, content, mood)
                editing = false
            }
        )
    }
}

@Composable
internal fun JournalEditorDialog(
    initialTitle: String = "",
    initialContent: String = "",
    initialDate: String = LocalDate.now().toString(),
    initialMood: String? = null,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String?) -> Unit
) {
    var title by rememberSaveable { mutableStateOf(initialTitle) }
    var content by rememberSaveable { mutableStateOf(initialContent) }
    var date by rememberSaveable { mutableStateOf(initialDate) }
    var mood by rememberSaveable { mutableStateOf(initialMood) }
    TandemPopup(
        onDismissRequest = onDismiss,
        title = { Text(if (initialTitle.isBlank()) "New journal entry" else "Edit entry") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(content, { content = it }, label = { Text("Entry") }, minLines = 4, modifier = Modifier.fillMaxWidth())
                FeatureChipRow(
                    listOf("GREAT", "GOOD", "OKAY", "LOW", "STRESSED"),
                    mood ?: "OKAY",
                    labelFor = { it.lowercase().replaceFirstChar { c -> c.uppercase() } },
                    onSelect = { mood = it }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(date, title, content, mood) }, enabled = title.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}


// ---- knowledge ----------------------------------------------------------------------

@Composable
internal fun KnowledgeScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit) = FeaturePage {
    FeatureHero(
        kicker = "Second brain",
        title = "Knowledge",
        subtitle = "Everything you've written down, findable in one search."
    )
    var query by rememberSaveable(state.knowledgeQuery) { mutableStateOf(state.knowledgeQuery) }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        label = { Text("Search notes, tags, ideas…") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = {
            TextButton(onClick = { vm.searchKnowledge(query) }) { Text("Go") }
        }
    )
    val items = state.knowledgeItems
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        KpiTile(Icons.Default.Lightbulb, items.size.toString(), "Notes", Modifier.weight(1f))
        KpiTile(
            Icons.Default.List,
            items.mapNotNull { it.category?.takeIf { c -> c.isNotBlank() } }.distinct().size.toString(),
            "Categories",
            Modifier.weight(1f)
        )
        KpiTile(
            Icons.Default.MenuBook,
            items.count { !it.url.isNullOrBlank() }.toString(),
            "Links",
            Modifier.weight(1f)
        )
    }
    SectionLabel("Notes", if (items.isEmpty()) null else items.size.toString())
    if (items.isEmpty()) {
        PreviewEmpty("Nothing found", "No notes match. Capture a reference to get started.")
    } else {
        items.forEachIndexed { index, item ->
            StaggeredReveal(index) { KnowledgeCard(item, vm) }
        }
    }
    PreviewAddButton("New knowledge note", onAdd)
}

@Composable
private fun KnowledgeCard(item: KnowledgeItemDto, vm: AppViewModel) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.category?.takeIf { it.isNotBlank() }?.let { TagChip(it, MaterialTheme.colorScheme.primary) }
                    item.type?.takeIf { it.isNotBlank() }?.let { TagChip(prettyEnum(it), PreviewAmber) }
                }
                if (item.canDelete) {
                    IconButton(onClick = { vm.deleteKnowledgeItem(item.id) }) { Icon(Icons.Default.DeleteOutline, "Delete note") }
                }
            }
            Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            AnimatedVisibility(
                visible = expanded,
                enter = TandemMotion.expand(),
                exit = TandemMotion.collapse()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.content?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    item.tags?.takeIf { it.isNotBlank() }?.let {
                        Text("Tags: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    item.url?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (!expanded) {
                item.content?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Collapse" else "Open") }
        }
    }
}


// ---- time tracking -----------------------------------------------------------------

/**
 * The live elapsed clock for a running timer. Its once-a-second tick is local
 * to this composable, so only this text recomposes each second.
 */
@Composable
private fun TrackingClockText(startedAt: String?) {
    var nowTick by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(startedAt) {
        while (startedAt != null) {
            nowTick = LocalDateTime.now()
            // Wake on the next whole second instead of drifting.
            delay(1000L - (System.currentTimeMillis() % 1000L))
        }
    }
    val elapsedSeconds = startedAt?.let { started ->
        runCatching {
            val start = runCatching { LocalDateTime.parse(started.removeSuffix("Z")) }
                .getOrElse { LocalDate.now().atTime(LocalTime.parse(started.substringAfter('T', started).take(8))) }
            java.time.Duration.between(start, nowTick).seconds.coerceAtLeast(0)
        }.getOrNull()
    }
    Text(
        formatDuration(elapsedSeconds ?: 0),
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.ExtraBold,
        color = Color.White
    )
}

@Composable
internal fun TimeTrackingScreen(state: AppState, vm: AppViewModel) = FeaturePage {
    val tracker = state.timeTracker
    FeatureHero(
        kicker = "Where it went",
        title = "Time Tracking",
        subtitle = "One running timer, honest logs, no spreadsheet."
    )
    val active = tracker?.active
    // The once-a-second tick lives in TrackingClockText below, so it only
    // recomposes the big clock text — not this whole screen with its KPI
    // tiles and 20 recent-log cards, as it did when the tick state was here.
    // Gradient tracker card, as in the preview.
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(previewGradient())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (active != null) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
            }
            Text(
                if (active != null) "TRACKING NOW" else "PAUSED",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.4.sp,
                color = Color.White.copy(alpha = 0.82f)
            )
        }
        TrackingClockText(active?.startedAt)
        Text(
            active?.taskTitle ?: active?.activityTitle ?: "No timer running",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.88f)
        )
        Spacer(Modifier.height(10.dp))
        if (active != null) {
            Button(
                onClick = { vm.stopTimer() },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(Icons.Default.Stop, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Stop & log", fontWeight = FontWeight.ExtraBold)
            }
        } else {
            Button(
                onClick = { vm.startTimer(null, null) },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Start timer", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
    val recent = tracker?.recent.orEmpty()
    val today = LocalDate.now().toString()
    val todaySeconds = recent.filter { it.startedAt?.take(10) == today }.sumOf { it.durationSeconds }
    val totalSeconds = recent.sumOf { it.durationSeconds }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        KpiTile(Icons.Default.Schedule, formatMinutesShort(todaySeconds / 60), "Today", Modifier.weight(1f))
        KpiTile(Icons.Default.List, recent.size.toString(), "Sessions", Modifier.weight(1f))
        KpiTile(Icons.Default.Timer, formatMinutesShort(totalSeconds / 60), "Logged", Modifier.weight(1f))
    }
    SectionLabel("Recent logs", if (recent.isEmpty()) null else recent.size.toString())
    if (recent.isEmpty()) {
        PreviewEmpty("No tracked time yet", "Start the timer and your first log lands here.")
    } else {
        recent.take(20).forEachIndexed { index, entry ->
            StaggeredReveal(index) {
                FeatureCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Box(
                            Modifier
                                .width(4.dp)
                                .height(38.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                entry.taskTitle ?: entry.activityTitle ?: "Tracked session",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                formatDate(entry.startedAt?.substringBefore('T')),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            formatDuration(entry.durationSeconds),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}


// ---- quick capture -------------------------------------------------------------------

@Composable
internal fun QuickCaptureScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit) = FeaturePage {
    FeatureHero(
        kicker = "No friction",
        title = "Quick Capture",
        subtitle = "Catch the thought before it leaves. Sort it when you're ready."
    )
    val captures = state.captures
    val toSort = captures.count { !it.converted }
    // Indigo capture hero; the existing capture dialog does the typing, so the
    // button opens it rather than faking an inline field with no API behind it.
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                previewGradient()
            )
            .padding(19.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            "What's on your mind?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White
        )
        Text(
            "One line is enough. It lands in the inbox below.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.82f)
        )
        Spacer(Modifier.height(6.dp))
        Button(
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            )
        ) {
            Icon(Icons.Default.Bolt, null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
            Text("Capture it", fontWeight = FontWeight.ExtraBold)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        KpiTile(Icons.Default.Bolt, toSort.toString(), "To sort", Modifier.weight(1f))
        KpiTile(Icons.Default.CheckCircle, captures.count { it.converted }.toString(), "Organised", Modifier.weight(1f))
        KpiTile(Icons.Default.List, captures.size.toString(), "Captured", Modifier.weight(1f))
    }
    SectionLabel("Inbox", "$toSort to sort")
    if (captures.isEmpty()) {
        PreviewEmpty("Inbox empty", "Everything captured has a home.")
    } else {
        captures.forEachIndexed { index, item ->
            StaggeredReveal(index) { CaptureCard(item, vm) }
        }
    }
}

@Composable
private fun CaptureCard(item: QuickCaptureItemDto, vm: AppViewModel) {
    var menuOpen by remember { mutableStateOf(false) }
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TagChip(
                    prettyEnum(item.type).ifBlank { "Note" },
                    if (item.type == "TASK") MaterialTheme.colorScheme.primary else PreviewIndigo
                )
                Spacer(Modifier.weight(1f))
                if (item.converted) {
                    TagChip("→ ${prettyEnum(item.convertedType).ifBlank { "Organised" }}", PreviewMint)
                }
            }
            Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            item.details?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!item.converted) {
                Box {
                    Button(onClick = { menuOpen = true }) { Text("Organise") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        listOf("TASK", "GOAL", "JOURNAL", "LEARNING", "KNOWLEDGE").forEach { target ->
                            DropdownMenuItem(
                                text = { Text(prettyEnum(target)) },
                                onClick = {
                                    menuOpen = false
                                    vm.convertQuickCapture(item.id, target)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}


// ---- weekly plan ----------------------------------------------------------------------

@Composable
internal fun WeeklyPlanScreen(state: AppState, vm: AppViewModel, onSave: () -> Unit) = FeaturePage {
    val plan = state.weeklyPlan
    FeatureHero(
        kicker = "This week",
        title = "Weekly Plan",
        subtitle = "Priorities, allocation and the week in review."
    )
    if (plan == null) {
        PreviewEmpty("Loading your week…", "Your priorities and allocations are on their way.")
        return@FeaturePage
    }
    if (plan.owners.size > 1) {
        FeatureChipRow(
            plan.owners.map { it.id.toString() },
            plan.ownerId.toString(),
            labelFor = { id -> plan.owners.firstOrNull { it.id.toString() == id }?.label ?: id },
            onSelect = { vm.selectWeeklyOwner(it.toLongOrNull()) }
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        KpiTile(Icons.Default.CheckCircle, (plan.review?.completedTasks ?: 0).toString(), "Completed", Modifier.weight(1f))
        KpiTile(Icons.Default.List, (plan.review?.unfinishedTasks ?: 0).toString(), "Remaining", Modifier.weight(1f))
        KpiTile(Icons.Default.Timer, formatMinutesShort((plan.review?.focusMinutes ?: 0).toLong()), "Focus", Modifier.weight(1f))
    }
    // Day rows for the current week, built from the real allocations: the bar
    // shows each day's share of the busiest day, never invented load.
    SectionLabel("Your week", "${plan.allocations.size} scheduled")
    val today = LocalDate.now()
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val byDay = plan.allocations.groupBy { it.plannedDay?.take(10) }
    val busiest = (0L..6L).maxOf { byDay[monday.plusDays(it).toString()]?.size ?: 0 }.coerceAtLeast(1)
    (0L..6L).forEach { offset ->
        val date = monday.plusDays(offset)
        val dayAllocations = byDay[date.toString()].orEmpty()
        val isToday = date == today
        StaggeredReveal(offset.toInt()) {
            FeatureCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        Modifier
                            .width(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .then(
                                if (isToday) Modifier.background(previewGradient())
                                else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            )
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            date.format(cachedFormatter("EEE")).uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isToday) Color.White.copy(alpha = 0.78f)
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isToday) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            when {
                                dayAllocations.isEmpty() -> "Open day"
                                else -> dayAllocations.first().taskTitle ?: "Scheduled work"
                            } + if (isToday) " · today" else "",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            when (dayAllocations.size) {
                                0 -> "Nothing allocated"
                                1 -> "1 task allocated"
                                else -> "${dayAllocations.size} tasks allocated"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PreviewProgress(dayAllocations.size.toFloat() / busiest)
                    }
                    Text(
                        "${dayAllocations.size * 100 / busiest}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    SectionLabel("Priorities & reflection")
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("PRIORITIES", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(plan.priorities?.takeIf { it.isNotBlank() } ?: "Not set yet", style = MaterialTheme.typography.bodyLarge)
            Text("REFLECTION", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(plan.reflection?.takeIf { it.isNotBlank() } ?: "Not set yet", style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Target tasks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(plan.targetTasks.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                }
                Column(Modifier.weight(1f)) {
                    Text("Planned focus", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMinutesShort(plan.plannedFocusMinutes.toLong()), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                }
            }
            if (plan.editable) {
                Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Edit this week") }
            }
        }
    }
    if (plan.allocations.isNotEmpty()) {
        SectionLabel("Scheduled this week", plan.allocations.size.toString())
        FeatureCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.allocations.forEach { allocation ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier.width(4.dp).height(30.dp).clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            allocation.taskTitle ?: "Task",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(formatDate(allocation.plannedDay), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}


// ---- learning paths ---------------------------------------------------------------------

@Composable
internal fun LearningScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit) = FeaturePage {
    FeatureHero(
        kicker = "Path",
        title = "Learning",
        subtitle = "Paths, topics and practice time — one topic at a time."
    )
    val paths = state.learningPaths
    val topics = paths.flatMap { it.topics }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        KpiTile(Icons.Default.School, paths.size.toString(), "Paths", Modifier.weight(1f))
        KpiTile(
            Icons.Default.CheckCircle,
            "${topics.count { it.status == "COMPLETED" }}/${topics.size}",
            "Topics done",
            Modifier.weight(1f)
        )
        KpiTile(
            Icons.Default.Timer,
            formatMinutesShort(topics.sumOf { it.practicedMinutes }.toLong()),
            "Practised",
            Modifier.weight(1f)
        )
    }
    SectionLabel("Your paths", if (paths.isEmpty()) null else paths.size.toString())
    if (paths.isEmpty()) {
        PreviewEmpty("No learning paths yet", "Start one to track your progress.")
    } else {
        paths.forEachIndexed { index, path ->
            StaggeredReveal(index) { LearningPathCard(path, vm) }
        }
    }
    PreviewAddButton("New learning path", onAdd)
}

@Composable
private fun LearningPathCard(path: LearningPathDto, vm: AppViewModel) {
    var expanded by rememberSaveable(path.id) { mutableStateOf(false) }
    var addingTopic by remember { mutableStateOf(false) }
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                IconTile(Icons.Default.School, PreviewMint)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(path.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(
                            path.status?.takeIf { it.isNotBlank() }?.let { prettyEnum(it) },
                            path.category?.takeIf { it.isNotBlank() },
                            "${path.topics.count { it.status == "COMPLETED" }} of ${path.topics.size} topics"
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text("${path.progress}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
            }
            PreviewProgress(path.progress.coerceIn(0, 100) / 100f)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Path progress", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${path.progress}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
            }
            AnimatedVisibility(
                visible = expanded,
                enter = TandemMotion.expand(),
                exit = TandemMotion.collapse()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    path.description?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    if (path.topics.isEmpty()) {
                        Text("No topics yet.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        // Preview path nodes: numbered/check dots down a rail.
                        val currentIndex = path.topics.indexOfFirst { it.status != "COMPLETED" }
                        path.topics.forEachIndexed { topicIndex, topic ->
                            val done = topic.status == "COMPLETED"
                            val isCurrent = topicIndex == currentIndex
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    Modifier
                                        .size(43.dp)
                                        .clip(CircleShape)
                                        .then(
                                            when {
                                                done -> Modifier.background(PreviewMint)
                                                isCurrent -> Modifier.background(previewGradient())
                                                else -> Modifier
                                                    .background(MaterialTheme.colorScheme.surface)
                                                    .border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (done) {
                                        Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    } else {
                                        Text(
                                            (topicIndex + 1).toString(),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isCurrent) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(topic.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOfNotNull(
                                            topic.status?.takeIf { it.isNotBlank() }?.let { prettyEnum(it) },
                                            topic.practicedMinutes.takeIf { it > 0 }?.let { "${it}m practised" },
                                            if (isCurrent) "in progress" else null
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = {
                                    vm.updateLearningTopic(
                                        path.id,
                                        topic.id,
                                        com.tandem.mobile.data.LearningTopicUpdate(
                                            status = if (done) "IN_PROGRESS" else "COMPLETED",
                                            practicedMinutes = topic.practicedMinutes,
                                            notes = topic.notes
                                        )
                                    )
                                }) { Text(if (done) "Reopen" else "Done") }
                            }
                        }
                    }
                    TextButton(onClick = { addingTopic = true }) { Text("Add topic") }
                }
            }
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Collapse" else "Open path") }
        }
    }
    if (addingTopic) {
        var topicTitle by remember { mutableStateOf("") }
        TandemPopup(
            onDismissRequest = { addingTopic = false },
            title = { Text("Add topic") },
            text = { OutlinedTextField(topicTitle, { topicTitle = it }, label = { Text("Topic title") }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(
                    onClick = { vm.addLearningTopic(path.id, topicTitle); addingTopic = false },
                    enabled = topicTitle.isNotBlank()
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { addingTopic = false }) { Text("Cancel") } }
        )
    }
}


// ---- achievements ------------------------------------------------------------------------

@Composable
internal fun AchievementsScreen(state: AppState, vm: AppViewModel) = FeaturePage {
    val summary = state.achievements
    FeatureHero(
        kicker = "Badges",
        title = "Achievements",
        subtitle = "Badges earned across your workspace."
    )
    if (summary == null) {
        PreviewEmpty("Loading achievements…", "Your badges and streaks are on their way.")
        return@FeaturePage
    }
    val fraction = if (summary.totalCount > 0) summary.earnedCount.toFloat() / summary.totalCount else 0f
    // Gradient summary card in place of the preview's level/XP tracker: the API
    // exposes unlocked/total and streaks, not XP, so nothing here is invented.
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(previewGradient())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            "UNLOCKED · ${summary.earnedCount} OF ${summary.totalCount}",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.4.sp,
            color = Color.White.copy(alpha = 0.82f)
        )
        Text(
            if (summary.totalCount > 0 && summary.earnedCount >= summary.totalCount) "Every badge earned"
            else "${summary.totalCount - summary.earnedCount} badges to go",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White
        )
        Text(
            "Current streak ${summary.streak?.current ?: 0} · best ${summary.streak?.longest ?: 0}. Keep it alive.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.88f)
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.25f))
        ) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(999.dp)).background(rememberTandemSurfaceTokens().amberFill)
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        KpiTile(Icons.Default.EmojiEvents, "${summary.earnedCount}/${summary.totalCount}", "Unlocked", Modifier.weight(1f))
        KpiTile(Icons.Default.Bolt, (summary.streak?.current ?: 0).toString(), "Streak", Modifier.weight(1f))
        KpiTile(Icons.Default.Flag, (summary.streak?.longest ?: 0).toString(), "Best streak", Modifier.weight(1f))
    }
    SectionLabel("Badges", summary.achievements.size.toString())
    if (summary.achievements.isEmpty()) {
        PreviewEmpty("No badges yet", "Finish work in the workspace and badges land here.")
    }
    // Three-column badge grid, as in the preview.
    val medallions = listOf(PreviewAmber, PreviewSky, PreviewMint, PreviewIndigo)
    summary.achievements.chunked(3).forEachIndexed { rowIndex, rowBadges ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            rowBadges.forEachIndexed { columnIndex, badge ->
                val index = rowIndex * 3 + columnIndex
                FeatureCard(Modifier.weight(1f)) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 15.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .then(
                                    if (badge.earned) Modifier.background(
                                        Brush.radialGradient(
                                            listOf(medallions[index % medallions.size], medallions[index % medallions.size].copy(alpha = 0.72f))
                                        )
                                    )
                                    else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (badge.earned) Icons.Default.EmojiEvents else Icons.Default.Lock,
                                null,
                                tint = if (badge.earned) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Text(
                            badge.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            badge.earnedAt?.let { "Earned ${formatDate(it.substringBefore('T'))}" }
                                ?: badge.description ?: badge.code,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            repeat(3 - rowBadges.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}


// ---- challenges ----------------------------------------------------------------------------

@Composable
internal fun ChallengesScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit) = FeaturePage {
    FeatureHero(
        kicker = "Shared",
        title = "Challenges",
        subtitle = "Friendly pressure from your workspace. Log a day, watch the bars move."
    )
    val challenges = state.challenges
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        KpiTile(Icons.Default.Bolt, challenges.count { it.joined }.toString(), "Running", Modifier.weight(1f))
        KpiTile(Icons.Default.Flag, challenges.size.toString(), "Challenges", Modifier.weight(1f))
        KpiTile(
            Icons.Default.EmojiEvents,
            challenges.count { it.targetValue > 0 && it.progress >= it.targetValue }.toString(),
            "Completed",
            Modifier.weight(1f)
        )
    }
    SectionLabel("Shared targets", if (challenges.isEmpty()) null else challenges.size.toString())
    if (challenges.isEmpty()) {
        PreviewEmpty("No challenges yet", "Start one to work towards a target together.")
    } else {
        challenges.forEachIndexed { index, challenge ->
            StaggeredReveal(index) { ChallengeCard(challenge, vm) }
        }
    }
    PreviewAddButton("New challenge", onAdd)
}

@Composable
private fun ChallengeCard(challenge: ChallengeDto, vm: AppViewModel) {
    val targetFraction =
        if (challenge.targetValue <= 0) 0f
        else (challenge.progress.toFloat() / challenge.targetValue).coerceIn(0f, 1f)
    val progress by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(320),
        label = "challengeProgress"
    )
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                IconTile(Icons.Default.Bolt, PreviewAmber)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(challenge.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    challenge.description?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                TagChip("${(targetFraction * 100).toInt()}%", PreviewAmber)
            }
            // The API reports one shared progress value, so the preview's
            // you-vs-workspace pair becomes a single honest bar.
            PreviewProgress(progress)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "SHARED · ${(targetFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "${challenge.progress}${challenge.unit?.let { " $it" } ?: ""} of ${challenge.targetValue}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (challenge.joined) {
                Button(
                    onClick = {
                        vm.updateChallengeProgress(challenge.id, (challenge.progress + 1).coerceAtMost(challenge.targetValue))
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Log today (+1)", fontWeight = FontWeight.ExtraBold) }
            } else {
                OutlinedButton(
                    onClick = { vm.joinChallenge(challenge.id) },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Join challenge", fontWeight = FontWeight.ExtraBold) }
            }
        }
    }
}

// ---- calendar -------------------------------------------------------------------

/** One calendar entry flattened for display, with its type colour. */
internal data class CalendarDisplayEntry(
    val kind: String,
    val id: Long,
    val title: String,
    val startTime: String?,
    val endTime: String?,
    val ownerName: String?,
    val ownerId: Long? = null,
    /** True when the entry came from the viewer's own side of the day. */
    val mine: Boolean = false
)

/** A member who has at least one visible entry, identified for dots/legend/grouping. */
internal data class CalendarMember(
    val key: String,
    val ownerId: Long?,
    val name: String,
    val isViewer: Boolean
)

/** Month cells show at most this many member dots; the rest collapse into "+N". */
internal const val CALENDAR_MEMBER_DOT_CAP = 4

/** Fixed member palette size; index 0 is always the signed-in member. */
internal const val CALENDAR_MEMBER_PALETTE_SIZE = 8

/**
 * Stable identity for an entry's owner. The backend owner id wins (two members
 * may share a display name); older payloads without it fall back to the
 * mine/shared side plus the display name, which is all they carry.
 */
internal fun calendarMemberOf(entry: CalendarDisplayEntry, viewerId: Long?): CalendarMember {
    val isViewer = entry.mine || (viewerId != null && entry.ownerId == viewerId)
    val key = when {
        entry.ownerId != null -> "id:${entry.ownerId}"
        isViewer -> "viewer"
        else -> "name:${entry.ownerName?.trim()?.lowercase(Locale.getDefault()).orEmpty()}"
    }
    return CalendarMember(
        key = key,
        ownerId = entry.ownerId,
        name = entry.ownerName?.takeIf { it.isNotBlank() } ?: if (isViewer) "You" else "Member",
        isViewer = isViewer
    )
}

/**
 * One member per person in [entries], however many entries each has: the
 * viewer first, then by owner id (then name) so dot order is stable from day
 * to day and month to month.
 */
internal fun calendarMembersOf(
    entries: List<CalendarDisplayEntry>,
    viewerId: Long?
): List<CalendarMember> =
    entries.map { calendarMemberOf(it, viewerId) }
        .distinctBy { it.key }
        .sortedWith(
            compareByDescending<CalendarMember> { it.isViewer }
                .thenBy { it.ownerId ?: Long.MAX_VALUE }
                .thenBy { it.name.lowercase(Locale.getDefault()) }
        )

/** Members hidden behind the "+N" overflow on a month cell. */
internal fun calendarDotOverflow(memberCount: Int, cap: Int = CALENDAR_MEMBER_DOT_CAP): Int =
    (memberCount - cap).coerceAtLeast(0)

/**
 * Palette slot for a member: the viewer is always slot 0 (violet, as in the
 * approved preview); everyone else derives from their owner id, so the same
 * member keeps the same colour on every day and in every month. Name-hash
 * fallback only for payloads without an owner id.
 */
internal fun calendarMemberColorIndex(member: CalendarMember): Int {
    if (member.isViewer) return 0
    val seed = member.ownerId ?: member.name.lowercase(Locale.getDefault()).hashCode().toLong()
    return 1 + Math.floorMod(seed, (CALENDAR_MEMBER_PALETTE_SIZE - 1).toLong()).toInt()
}

/** Selected-day entries grouped by member, viewer first, entry order kept inside each group. */
internal fun groupCalendarEntriesByMember(
    entries: List<CalendarDisplayEntry>,
    viewerId: Long?
): List<Pair<CalendarMember, List<CalendarDisplayEntry>>> {
    val byKey = entries.groupBy { calendarMemberOf(it, viewerId).key }
    return calendarMembersOf(entries, viewerId).map { member -> member to byKey[member.key].orEmpty() }
}

internal fun calendarEntries(day: CalendarDayDto): List<CalendarDisplayEntry> {
    val entries = mutableListOf<CalendarDisplayEntry>()
    listOf(true to day.mine, false to day.shared).forEach { (mine, summary) ->
        summary?.classes.orEmpty().forEach {
            entries += CalendarDisplayEntry("Class", it.id, it.title, it.startTime, it.endTime, it.ownerName, it.ownerId, mine)
        }
        summary?.activities.orEmpty().forEach {
            entries += CalendarDisplayEntry("Activity", it.id, it.title, it.startTime, it.endTime, it.ownerName, it.ownerId, mine)
        }
        summary?.tasks.orEmpty().forEach {
            entries += CalendarDisplayEntry("Task", it.id, it.title, it.startTime, it.endTime, it.ownerName, it.ownerId, mine)
        }
        summary?.goals.orEmpty().forEach {
            entries += CalendarDisplayEntry("Goal", it.id, it.title, it.startTime, it.endTime, it.ownerName, it.ownerId, mine)
        }
    }
    // Belt-and-braces: the backend partitions mine/shared, but never render the
    // same entry twice if a payload ever overlaps the two sides again.
    return entries.distinctBy { it.kind to it.id }.sortedBy { it.startTime ?: "99:99" }
}

/**
 * Entries for every day of [month], built once per month payload. The month
 * grid, week timeline and agenda previously called [calendarEntries] (build +
 * distinct + sort) for every day cell on every recomposition.
 */
@Composable
private fun rememberCalendarEntriesByDate(
    month: CalendarMonthDto
): Map<String, List<CalendarDisplayEntry>> = remember(month) {
    month.days.associate { day -> day.date.take(10) to calendarEntries(day) }
}

/**
 * Member dot colours (preview palette first: violet, teal, amber, rose).
 * Mid-tone hues stay readable on every theme's light and dark surfaces, so
 * member identity does not change when the user switches themes.
 */
private val CalendarMemberPalette = listOf(
    Color(0xFF7C6CF0), Color(0xFF0E9F8A), Color(0xFFD97706), Color(0xFFE11D63),
    Color(0xFF0284C7), Color(0xFF4D9F0C), Color(0xFFEA580C), Color(0xFFC026D3)
)

private fun calendarMemberColor(member: CalendarMember): Color =
    CalendarMemberPalette[calendarMemberColorIndex(member)]

@Composable
private fun calendarKindColor(kind: String): Color = when (kind) {
    "Class" -> PreviewSky
    "Activity" -> PreviewIndigo
    "Task" -> PreviewMint
    else -> PreviewEmber
}

private fun entryMinutes(value: String?): Int? = runCatching {
    val time = LocalTime.parse(value!!.take(5))
    time.hour * 60 + time.minute
}.getOrNull()

/**
 * The calendar workspace: Month, Week and Agenda over the same month data.
 *
 * <p>Layout follows the approved preview: gradient hero with a Today pill, a
 * segmented Month/Week/Agenda control, member pill legend, month grid with one
 * dot per member who has anything that day (cap four, then "+N") and a
 * selected-day list grouped by member, a real hour-timeline week (06:00–22:00, time
 * gutter, positioned entry blocks, now-line) and an agenda with date tiles.
 * Entry types are colour-graded (class sky, activity indigo, task mint, goal
 * ember), today carries a ring, the selected day a gradient, and tapping a
 * day or an entry springs its entries up in the existing bottom sheet.
 * Week/Agenda keep entry-type colours. Adding an event reuses the existing
 * planner editor callbacks.
 */
@Composable
internal fun CalendarWorkspaceScreen(
    state: AppState,
    vm: AppViewModel,
    onAdd: () -> Unit,
    onAddAt: (LocalDate, LocalTime) -> Unit,
    onEdit: (com.tandem.mobile.data.PlannerDto) -> Unit,
    onEditRoutine: (com.tandem.mobile.data.RoutineDto) -> Unit,
    canCreate: Boolean,
    onOpenPlanner: ((String) -> Unit)? = null
) {
    var view by rememberSaveable { mutableStateOf("Month") }
    var selectedDate by rememberSaveable(state.calendarDate) { mutableStateOf(state.calendarDate) }
    var sheetDate by rememberSaveable { mutableStateOf<String?>(null) }
    val month = state.calendarMonth
    val monthLabel = month?.let {
        runCatching {
            java.time.YearMonth.parse(it.month.take(7))
                .format(cachedFormatter("MMMM yyyy"))
        }.getOrDefault(it.month)
    } ?: "Calendar"
    FeaturePage {
        FeatureHero(
            kicker = monthLabel,
            title = "Calendar",
            subtitle = when (view) {
                "Week" -> "Your week on a timeline, with the now-line where you actually are."
                "Agenda" -> "What is coming, in order. Tap any day."
                else -> "One dot per member. Tap any day."
            },
            trailingLabel = "Today",
            onTrailing = {
                val today = month?.today?.take(10) ?: LocalDate.now().toString()
                selectedDate = today
                vm.calendarMonth(today)
            }
        )
        CalendarSegmentedControl(view) { view = it }
        if (month == null) {
            PreviewEmpty("Loading the calendar…", "Your schedule is on its way.")
        } else {
            when (view) {
                "Week" -> CalendarWeekView(
                    month = month,
                    selectedDate = selectedDate,
                    onShiftWeek = { weeks ->
                        val target = runCatching { LocalDate.parse(selectedDate) }
                            .getOrDefault(LocalDate.now()).plusWeeks(weeks.toLong())
                        selectedDate = target.toString()
                        vm.calendarMonth(target.toString())
                    },
                    onSelectDay = { day ->
                        selectedDate = day.date.take(10)
                        sheetDate = day.date.take(10)
                    }
                )
                "Agenda" -> CalendarAgendaView(month, selectedDate) { day ->
                    selectedDate = day.date.take(10)
                    sheetDate = day.date.take(10)
                }
                else -> {
                    CalendarMonthHeader(
                        month = month,
                        onPrevious = {
                            val target = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
                                .minusMonths(1).withDayOfMonth(1)
                            selectedDate = target.toString()
                            vm.calendarMonth(target.toString())
                        },
                        onNext = {
                            val target = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
                                .plusMonths(1).withDayOfMonth(1)
                            selectedDate = target.toString()
                            vm.calendarMonth(target.toString())
                        }
                    )
                    CalendarMonthGrid(month, selectedDate, state.accountId) { day ->
                        selectedDate = day.date.take(10)
                        sheetDate = day.date.take(10)
                    }
                    CalendarMemberLegend(month, state.accountId)
                    val selectedDay = month.days.firstOrNull { it.date.take(10) == selectedDate }
                    val selectedEntries = remember(month, selectedDate) {
                        selectedDay?.let { calendarEntries(it) }.orEmpty()
                    }
                    SectionLabel(
                        formatDate(selectedDate) + if (selectedDay?.today == true) " · today" else "",
                        if (selectedEntries.isEmpty()) "Clear"
                        else "${selectedEntries.size} ${if (selectedEntries.size == 1) "event" else "events"}"
                    )
                    if (selectedEntries.isEmpty()) {
                        PreviewEmpty("A clear day", "Nothing scheduled. Guard it or use it.")
                    } else if (selectedDay != null) {
                        var revealIndex = 0
                        groupCalendarEntriesByMember(selectedEntries, state.accountId)
                            .forEach { (member, memberEntries) ->
                                CalendarMemberGroupHeader(member, memberEntries.size)
                                memberEntries.forEach { entry ->
                                    StaggeredReveal(revealIndex++) {
                                        CalendarEventRow(entry, memberColor = calendarMemberColor(member)) {
                                            sheetDate = selectedDay.date.take(10)
                                        }
                                    }
                                }
                            }
                    }
                }
            }
            if (canCreate) {
                PreviewAddButton("New event on ${formatDate(selectedDate)}") {
                    val date = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
                    onAddAt(date, LocalTime.of(9, 0))
                }
            }
            onOpenPlanner?.let { open ->
                TextButton(onClick = { open(selectedDate) }) { Text("Open the full planner") }
            }
        }
    }
    val sheetDay = sheetDate?.let { date -> month?.days?.firstOrNull { it.date.take(10) == date } }
    if (sheetDay != null) {
        CalendarDaySheet(
            day = sheetDay,
            viewerId = state.accountId,
            canCreate = canCreate,
            onDismiss = { sheetDate = null },
            onAdd = {
                val date = runCatching { LocalDate.parse(sheetDay.date.take(10)) }.getOrDefault(LocalDate.now())
                sheetDate = null
                onAddAt(date, LocalTime.of(9, 0))
            }
        )
    }
}

/** Preview segmented control: muted track, raised selected segment with icon. */
@Composable
private fun CalendarSegmentedControl(selected: String, onSelect: (String) -> Unit) {
    val options = listOf(
        "Month" to Icons.Default.CalendarMonth,
        "Week" to Icons.Default.ViewWeek,
        "Agenda" to Icons.Default.List
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (label, icon) ->
            val isSelected = label == selected
            Row(
                Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (isSelected) Modifier.background(MaterialTheme.colorScheme.surface)
                        else Modifier
                    )
                    .clickable { onSelect(label) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon,
                    null,
                    modifier = Modifier.size(15.dp),
                    tint = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CalendarNavRow(label: String, subLabel: String, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(13.dp))
                .clickable { onPrevious() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.ChevronLeft, "Previous") }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            Text(
                subLabel.uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(13.dp))
                .clickable { onNext() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.ChevronRight, "Next") }
    }
}

@Composable
private fun CalendarMonthHeader(
    month: CalendarMonthDto,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val label = runCatching {
        java.time.YearMonth.parse(month.month.take(7))
            .format(cachedFormatter("MMMM yyyy"))
    }.getOrDefault(month.month)
    CalendarNavRow(label, "Use the arrows", onPrevious, onNext)
}

/** Pill legend, one chip per entry type. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CalendarLegend() {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf("Class", "Activity", "Task", "Goal").forEach { kind ->
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(calendarKindColor(kind))
                )
                Text(kind, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Pill legend for the month dots: one chip per member visible this month, viewer first. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CalendarMemberLegend(month: CalendarMonthDto, viewerId: Long?) {
    val members = remember(month, viewerId) {
        calendarMembersOf(month.days.flatMap { calendarEntries(it) }, viewerId)
    }
    if (members.isEmpty()) return
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        members.forEach { member ->
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(calendarMemberColor(member))
                )
                Text(
                    member.name + if (member.isViewer) " (you)" else "",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Group heading over one member's selected-day entries, in their dot colour. */
@Composable
private fun CalendarMemberGroupHeader(member: CalendarMember, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(calendarMemberColor(member))
        )
        Text(
            member.name + if (member.isViewer) " (you)" else "",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "· $count ${if (count == 1) "item" else "items"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CalendarMonthGrid(
    month: CalendarMonthDto,
    selectedDate: String,
    viewerId: Long?,
    onSelectDay: (CalendarDayDto) -> Unit
) {
    val entriesByDate = rememberCalendarEntriesByDate(month)
    val leadingBlanks = month.days.firstOrNull()?.date?.take(10)
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?.dayOfWeek?.value?.minus(1) ?: 0
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(Modifier.fillMaxWidth()) {
                listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN").forEach { label ->
                    Text(
                        label,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            var dayIndex = 0
            while (dayIndex < leadingBlanks + month.days.size) {
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) {
                        val cell = if (dayIndex < leadingBlanks) null
                        else month.days.getOrNull(dayIndex - leadingBlanks)
                        CalendarCell(
                            cell,
                            cell?.let { entriesByDate[it.date.take(10)] }.orEmpty(),
                            selectedDate,
                            viewerId,
                            Modifier.weight(1f)
                        ) {
                            if (cell != null) onSelectDay(cell)
                        }
                        dayIndex++
                    }
                }
            }
        }
    }
}

/**
 * Week view as a real hour timeline: 06:00–22:00 rows, a time gutter, one
 * column per day, entry blocks positioned by start/duration and coloured by
 * type (overlaps share the column in lanes), and a now-line when today is in
 * the week. Tapping a day header or an entry opens the existing day sheet.
 * Entries with no time, or outside the window, are listed above the timeline
 * so nothing is hidden.
 */
@Composable
private fun CalendarWeekView(
    month: CalendarMonthDto,
    selectedDate: String,
    onShiftWeek: (Int) -> Unit,
    onSelectDay: (CalendarDayDto) -> Unit
) {
    val selected = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
    val monday = selected.minusDays((selected.dayOfWeek.value - 1).toLong())
    val days = (0L..6L).map { monday.plusDays(it) }
    val byDate = remember(month) { month.days.associateBy { it.date.take(10) } }
    val entriesByDate = rememberCalendarEntriesByDate(month)
    val today = runCatching { LocalDate.parse(month.today.take(10)) }.getOrDefault(LocalDate.now())
    val startHour = 6
    val endHour = 22
    val hourHeight = 46.dp
    val gutterWidth = 46.dp
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            // Wake on the next minute boundary so the now-line flips on time.
            delay(60_000L - (System.currentTimeMillis() % 60_000L))
        }
    }
    val rangeLabel = days.first().format(cachedFormatter("d MMM")) +
        " – " + days.last().format(cachedFormatter("d MMM"))
    CalendarNavRow(rangeLabel, "A real timeline", { onShiftWeek(-1) }, { onShiftWeek(1) })

    // Untimed / out-of-window entries stay visible above the timeline.
    val offTimeline = days.flatMap { date ->
        val day = byDate[date.toString()]
        (day?.let { entriesByDate[it.date.take(10)] } ?: return@flatMap emptyList()).filter { entry ->
            val start = entryMinutes(entry.startTime)
            start == null || start < startHour * 60 || start >= endHour * 60
        }.map { date to it }
    }
    if (offTimeline.isNotEmpty()) {
        SectionLabel("Any time", offTimeline.size.toString())
        offTimeline.forEach { (date, entry) ->
            val day = byDate[date.toString()]
            CalendarEventRow(entry, dayLabel = formatDate(date.toString())) {
                if (day != null) onSelectDay(day)
            }
        }
    }

    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)) {
            // Day headers
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.width(gutterWidth))
                days.forEach { date ->
                    val day = byDate[date.toString()]
                    val isSelected = date.toString() == selectedDate
                    val isToday = date == today
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .then(
                                when {
                                    isSelected -> Modifier.background(previewGradient())
                                    isToday -> Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                                    else -> Modifier
                                }
                            )
                            .clickable(enabled = day != null) { if (day != null) onSelectDay(day) }
                            .padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            date.format(cachedFormatter("EEE"))
                                .uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isSelected) Color.White.copy(alpha = 0.8f)
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                        val kinds = day?.let { entriesByDate[it.date.take(10)] }.orEmpty()
                            .map { it.kind }.distinct().take(3)
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (kinds.isEmpty()) {
                                Spacer(Modifier.size(5.dp))
                            } else {
                                kinds.forEach { kind ->
                                    Box(
                                        Modifier.size(5.dp).clip(CircleShape).background(
                                            if (isSelected) Color.White else calendarKindColor(kind)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            // Hour timeline
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(hourHeight * (endHour - startHour))
            ) {
                // Hour rows + gutter labels
                Column(Modifier.fillMaxSize()) {
                    (startHour until endHour).forEach { hour ->
                        Row(
                            Modifier.fillMaxWidth().height(hourHeight),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                LocalTime.of(hour, 0).format(
                                    cachedFormatter("h a")
                                ),
                                Modifier.width(gutterWidth).padding(end = 8.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(1.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )
                        }
                    }
                }
                // Day columns with positioned entry blocks
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(start = gutterWidth)
                ) {
                    days.forEach { date ->
                        val day = byDate[date.toString()]
                        val timed = day?.let { entriesByDate[it.date.take(10)] }.orEmpty().filter { entry ->
                            val start = entryMinutes(entry.startTime)
                            start != null && start >= startHour * 60 && start < endHour * 60
                        }
                        // Simple lanes so overlapping entries sit side by side.
                        val laneEnds = mutableListOf<Int>()
                        val placed = timed.map { entry ->
                            val start = entryMinutes(entry.startTime) ?: startHour * 60
                            val end = entryMinutes(entry.endTime)
                                ?.takeIf { it > start } ?: (start + 60)
                            var lane = 0
                            while (lane < laneEnds.size && laneEnds[lane] > start) lane++
                            if (lane == laneEnds.size) laneEnds += end else laneEnds[lane] = end
                            Triple(entry, lane, end)
                        }
                        val lanes = laneEnds.size.coerceAtLeast(1)
                        BoxWithConstraints(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(
                                    if (date == today) Modifier.background(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    ) else Modifier
                                )
                                .clickable(enabled = day != null) { if (day != null) onSelectDay(day) }
                        ) {
                            placed.forEach { (entry, lane, end) ->
                                val start = entryMinutes(entry.startTime) ?: startHour * 60
                                val top = hourHeight * ((start - startHour * 60) / 60f)
                                val blockHeight = (hourHeight * ((end - start) / 60f))
                                    .coerceAtLeast(28.dp)
                                val color = calendarKindColor(entry.kind)
                                val laneWidth = maxWidth / lanes
                                Column(
                                    Modifier
                                        .width(laneWidth)
                                        .offset(x = laneWidth * lane, y = top)
                                        .padding(start = 1.dp, end = 2.dp)
                                        .height(blockHeight)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(color.copy(alpha = 0.18f))
                                        .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                                        .clickable { if (day != null) onSelectDay(day) }
                                        .padding(horizontal = 4.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        entry.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (blockHeight >= 44.dp) {
                                        Text(
                                            listOfNotNull(
                                                entry.startTime?.let { formatClock(it.take(5)) },
                                                entry.kind
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // Now-line when today is in this week and inside the window.
                val nowMinutes = now.hour * 60 + now.minute
                if (today in days && nowMinutes in (startHour * 60) until (endHour * 60)) {
                    val nowTop = hourHeight * ((nowMinutes - startHour * 60) / 60f)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .offset(y = nowTop)
                            .padding(start = gutterWidth - 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(10.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                            )
                            Box(
                                Modifier.weight(1f).height(2.dp)
                                    .background(MaterialTheme.colorScheme.error)
                            )
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MaterialTheme.colorScheme.error)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    "Now · " + now.format(cachedFormatter("h:mm a")),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    CalendarLegend()
}

/** Agenda: date-tile group headers with event rows and a now-line for today. */
@Composable
private fun CalendarAgendaView(
    month: CalendarMonthDto,
    selectedDate: String,
    onSelectDay: (CalendarDayDto) -> Unit
) {
    val entriesByDate = rememberCalendarEntriesByDate(month)
    val daysWithEntries = remember(month, entriesByDate) {
        month.days.filter { entriesByDate[it.date.take(10)].orEmpty().isNotEmpty() }
    }
    if (daysWithEntries.isEmpty()) {
        PreviewEmpty("Nothing coming up", "Add an event below and it lands here.")
        CalendarLegend()
        return
    }
    val today = runCatching { LocalDate.parse(month.today.take(10)) }.getOrDefault(LocalDate.now())
    val nowMinutes = LocalTime.now().let { it.hour * 60 + it.minute }
    daysWithEntries.forEach { day ->
        val date = runCatching { LocalDate.parse(day.date.take(10)) }.getOrNull()
        val entries = entriesByDate[day.date.take(10)].orEmpty()
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                Modifier
                    .width(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .then(
                        if (day.today) Modifier.background(previewGradient())
                        else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    )
                    .clickable { onSelectDay(day) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    date?.format(cachedFormatter("EEE"))
                        ?.uppercase(Locale.getDefault()) ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (day.today) Color.White.copy(alpha = 0.78f)
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    date?.dayOfMonth?.toString() ?: "",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (day.today) Color.White else MaterialTheme.colorScheme.onSurface
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    when {
                        day.today -> "Today"
                        date == today.plusDays(1) -> "Tomorrow"
                        else -> date?.format(cachedFormatter("EEEE"))
                            ?: formatDate(day.date)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "${formatDate(day.date)} · ${entries.size} ${if (entries.size == 1) "event" else "events"}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        var nowPlaced = false
        entries.forEachIndexed { index, entry ->
            val start = entryMinutes(entry.startTime)
            if (day.today && !nowPlaced && start != null && start > nowMinutes) {
                AgendaNowLine()
                nowPlaced = true
            }
            StaggeredReveal(index) {
                CalendarEventRow(entry) { onSelectDay(day) }
            }
        }
        if (day.today && !nowPlaced) AgendaNowLine()
    }
    CalendarLegend()
}

@Composable
private fun AgendaNowLine() {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier.weight(1f).height(2.dp).clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.error)
        )
        Box(
            Modifier.clip(RoundedCornerShape(999.dp)).background(MaterialTheme.colorScheme.error)
                .padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Text(
                "Now · " + LocalTime.now().format(cachedFormatter("h:mm a")),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }
    }
}

/** Preview event row: when column, colour rail, title/meta, type chip. */
@Composable
private fun CalendarEventRow(
    entry: CalendarDisplayEntry,
    dayLabel: String? = null,
    memberColor: Color? = null,
    onClick: () -> Unit
) {
    val color = calendarKindColor(entry.kind)
    FeatureCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(13.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.width(56.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    entry.startTime?.let { formatClock(it.take(5)) } ?: dayLabel ?: "Any time",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                entry.endTime?.let {
                    Text(
                        "to ${formatClock(it.take(5))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Box(
                Modifier.width(4.dp).height(38.dp).clip(RoundedCornerShape(999.dp))
                    .background(memberColor ?: color)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(dayLabel, entry.ownerName).joinToString(" · ")
                        .ifBlank { entry.kind },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TagChip(entry.kind.uppercase(Locale.getDefault()), color)
        }
    }
}

@Composable
private fun CalendarEntryLine(entry: CalendarDisplayEntry, memberColor: Color? = null) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(width = 4.dp, height = 22.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(memberColor ?: calendarKindColor(entry.kind))
        )
        Column(Modifier.weight(1f)) {
            Text(entry.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    entry.startTime?.let { formatClock(it.take(5)) },
                    entry.kind,
                    entry.ownerName
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** The selected day's entries in a bottom sheet, with an add-event action. */
@Composable
private fun CalendarDaySheet(
    day: CalendarDayDto,
    viewerId: Long?,
    canCreate: Boolean,
    onDismiss: () -> Unit,
    onAdd: () -> Unit
) {
    val entries = remember(day) { calendarEntries(day) }
    TandemPopup(
        onDismissRequest = onDismiss,
        title = { Text(formatDate(day.date) + if (day.today) " · Today" else "") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entries.isEmpty()) {
                    Text(
                        "Nothing scheduled for this day.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    groupCalendarEntriesByMember(entries, viewerId).forEach { (member, memberEntries) ->
                        CalendarMemberGroupHeader(member, memberEntries.size)
                        memberEntries.forEach { entry ->
                            CalendarEntryLine(entry, memberColor = calendarMemberColor(member))
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (canCreate) {
                Button(onClick = onAdd) { Text("Add event") }
            } else {
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
internal fun CalendarMonthScreen(state: AppState, vm: AppViewModel) = FeaturePage {
    val month = state.calendarMonth
    FeatureHero(
        kicker = "Month",
        title = "Calendar",
        subtitle = "Everything scheduled in one month."
    )
    if (month == null) {
        PreviewEmpty("Loading the calendar…", "Your schedule is on its way.")
        return@FeaturePage
    }
    CalendarMemberLegend(month, state.accountId)
    CalendarMonthGrid(month, state.calendarDate, state.accountId) { day -> vm.calendarMonth(day.date.take(10)) }
    val entriesByDate = rememberCalendarEntriesByDate(month)
    month.days.filter { it.today || entriesByDate[it.date.take(10)].orEmpty().isNotEmpty() }
        .take(40).forEach { day ->
            CalendarDayRow(day, entriesByDate[day.date.take(10)].orEmpty())
        }
}

@Composable
private fun CalendarCell(
    day: CalendarDayDto?,
    entries: List<CalendarDisplayEntry>,
    selectedDate: String,
    viewerId: Long?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val selected = day != null && day.date.take(10) == selectedDate
    Box(
        modifier
            .height(56.dp)
            .padding(1.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(
                when {
                    selected -> Modifier.background(previewGradient())
                    day?.today == true -> Modifier.border(
                        2.dp,
                        MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(14.dp)
                    )
                    else -> Modifier
                }
            )
            .clickable(enabled = day != null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                day?.date?.takeLast(2)?.toIntOrNull()?.toString() ?: "",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (day?.today == true || selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = when {
                    selected -> Color.White
                    day?.today == true -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // One dot per member with anything that day (class, activity,
                // task or goal), in that member's stable colour; dots count
                // people, not items, and cap at four plus "+N" more members.
                val members = calendarMembersOf(entries, viewerId)
                if (members.isEmpty()) {
                    Spacer(Modifier.size(7.dp))
                } else {
                    members.take(CALENDAR_MEMBER_DOT_CAP).forEach { member ->
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(calendarMemberColor(member))
                                .then(
                                    if (selected) Modifier.border(1.dp, Color.White, CircleShape)
                                    else Modifier
                                )
                        )
                    }
                    val overflow = calendarDotOverflow(members.size)
                    if (overflow > 0) {
                        Text(
                            "+$overflow",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (selected) Color.White
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayRow(day: CalendarDayDto, entries: List<CalendarDisplayEntry>) {
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(formatDate(day.date), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            entries.forEach { entry -> CalendarEntryLine(entry) }
        }
    }
}

// ---- study notebook -----------------------------------------------------------------------------

@Composable
internal fun StudyNotebookScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit) = FeaturePage {
    FeatureHero(
        kicker = "Coursework",
        title = "Study Notebook",
        subtitle = "Daily pages and topics, notebook by notebook."
    )
    val notebooks = state.studyNotebooks
    val pages = state.studyPages
    val topics = pages.flatMap { it.page.topics }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        KpiTile(Icons.Default.MenuBook, notebooks.size.toString(), "Notebooks", Modifier.weight(1f))
        KpiTile(Icons.Default.List, pages.size.toString(), "Pages", Modifier.weight(1f))
        KpiTile(
            Icons.Default.CheckCircle,
            "${topics.count { it.history.lastOrNull()?.action == "COMPLETE" }}/${topics.size}",
            "Topics done",
            Modifier.weight(1f)
        )
    }
    SectionLabel("Notebooks", if (notebooks.isEmpty()) null else notebooks.size.toString())
    if (notebooks.isEmpty()) {
        PreviewEmpty("No notebooks yet", "Create one to start tracking study topics.")
    } else {
        notebooks.forEachIndexed { index, notebook ->
            StaggeredReveal(index) {
                val selected = state.selectedNotebookId == notebook.id
                FeatureCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TagChip("Notebook", MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.weight(1f))
                            if (selected) TagChip("Open now", PreviewMint)
                        }
                        Text(notebook.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Button(
                            onClick = { vm.openNotebook(notebook.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (selected) "Reopen" else "Open") }
                    }
                }
            }
        }
    }
    PreviewAddButton("New notebook", onAdd)
    if (state.selectedNotebookId != null) {
        SectionLabel("Pages", pages.size.toString())
        if (pages.isEmpty()) {
            PreviewEmpty("No pages yet", "Add today's page to start this notebook.")
        } else {
            pages.forEachIndexed { index, page ->
                StaggeredReveal(index) { StudyPageRow(page, vm) }
            }
        }
        PreviewAddButton("Add today's page") {
            vm.createStudyPage(state.selectedNotebookId!!, LocalDate.now().toString())
        }
    }
}

@Composable
private fun StudyPageRow(page: StudyPageRevisionDto, vm: AppViewModel) {
    val pageDate = runCatching { LocalDate.parse(page.page.date.take(10)) }.getOrNull()
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    Modifier
                        .width(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        pageDate?.format(cachedFormatter("EEE"))
                            ?.uppercase(Locale.getDefault()) ?: "DAY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        pageDate?.dayOfMonth?.toString() ?: "–",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(formatDate(page.page.date), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${page.page.topics.count { it.history.lastOrNull()?.action == "COMPLETE" }} of ${page.page.topics.size} topics done",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TagChip("rev ${page.version}", PreviewIndigo)
            }
            if (page.page.topics.isEmpty()) {
                Text("No topics on this page yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            page.page.topics.forEach { topic ->
                val completed = topic.history.lastOrNull()?.action == "COMPLETE"
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        if (completed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        null,
                        tint = if (completed) PreviewMint else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(topic.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = {
                        vm.transitionStudyTopic(page.page.id, topic.id, page.version, if (completed) "REOPEN" else "COMPLETE")
                    }) { Text(if (completed) "Reopen" else "Done") }
                }
            }
        }
    }
}
