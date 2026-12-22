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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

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
            .padding(horizontal = spacing.pagePadding, vertical = spacing.pagePadding),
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
    if (reduced) {
        content()
        return
    }
    val visible = remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(Unit) { visible.value = true }
    val progress by animateFloatAsState(
        targetValue = if (visible.value) 1f else 0f,
        animationSpec = tween(
            durationMillis = TandemMotion.MEDIUM,
            delayMillis = (index.coerceAtMost(6)) * 45,
            easing = TandemEaseOut
        ),
        label = "stagger"
    )
    Box(
        Modifier
            .alpha(progress)
            .graphicsLayer { translationY = (1f - progress) * 22f }
    ) { content() }
}

@Composable
internal fun FeatureHeading(title: String, subtitle: String? = null) {
    // The mockup opens every module with a full-width colour band carrying the screen name.
    // Compose padding cannot be negative, so widen the header past the page padding
    // with a layout modifier instead of crashing on a negative padding value.
    val pagePadding = LocalTandemSpacing.current.pagePadding
    TandemPageHeader(
        title = title,
        subtitle = subtitle,
        modifier = Modifier.layout { measurable, constraints ->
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
    )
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

private fun formatDate(value: String?): String = runCatching {
    LocalDate.parse(value).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
}.getOrDefault(value.orEmpty())

private fun formatClock(value: String?): String = runCatching {
    LocalTime.parse(value).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
}.getOrDefault(value.orEmpty())

private fun formatDuration(seconds: Long): String {
    val total = seconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val secs = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, secs) else "%02d:%02d".format(minutes, secs)
}

// ---- journal ------------------------------------------------------------------------

@Composable
internal fun JournalScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit) = FeaturePage {
    FeatureHeading("Journal", "Private reflections and daily notes")
    if (state.journalEntries.isEmpty()) {
        FeatureEmpty("No journal entries yet. Capture a thought to get started.")
    } else {
        state.journalEntries.forEachIndexed { index, entry ->
            StaggeredReveal(index) { JournalEntryCard(entry, vm) }
        }
    }
    OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("New entry") }
}

@Composable
private fun JournalEntryCard(entry: JournalEntryDto, vm: AppViewModel) {
    var expanded by rememberSaveable(entry.id) { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(entry.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        buildString {
                            append(formatDate(entry.date))
                            entry.mood?.let { append(" · ").append(it.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                            if (entry.hiddenFromMembers) append(" · Private")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (entry.canEdit) {
                    IconButton(onClick = { editing = true }) { Icon(Icons.Default.MenuBook, "Edit entry") }
                }
            }
            AnimatedVisibility(
                visible = expanded,
                enter = TandemMotion.expand(),
                exit = TandemMotion.collapse()
            ) {
                Text(entry.content, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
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
    FeatureHeading("Knowledge", "Notes, links and references")
    var query by rememberSaveable(state.knowledgeQuery) { mutableStateOf(state.knowledgeQuery) }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        label = { Text("Search") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        trailingIcon = {
            TextButton(onClick = { vm.searchKnowledge(query) }) { Text("Go") }
        }
    )
    if (state.knowledgeItems.isEmpty()) {
        FeatureEmpty("No notes match. Capture a reference to get started.")
    } else {
        state.knowledgeItems.forEachIndexed { index, item ->
            StaggeredReveal(index) { KnowledgeCard(item, vm) }
        }
    }
    OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("New note") }
}

@Composable
private fun KnowledgeCard(item: KnowledgeItemDto, vm: AppViewModel) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(item.type?.lowercase()?.replaceFirstChar { c -> c.uppercase() }, item.category).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (item.canDelete) {
                    IconButton(onClick = { vm.deleteKnowledgeItem(item.id) }) { Icon(Icons.Default.Check, "Delete note") }
                }
            }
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
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Collapse" else "Open") }
        }
    }
}

// ---- time tracking -----------------------------------------------------------------

@Composable
internal fun TimeTrackingScreen(state: AppState, vm: AppViewModel) = FeaturePage {
    val tracker = state.timeTracker
    FeatureHeading("Time tracking", "Track how long you spend on a task")
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val active = tracker?.active
            if (active != null) {
                Text(active.taskTitle ?: active.activityTitle ?: "Running timer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Started ${active.startedAt?.let { runCatching { LocalTime.parse(it.substringBefore('Z')).toString() }.getOrNull() } ?: ""}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = { vm.stopTimer() }, modifier = Modifier.fillMaxWidth()) { Text("Stop timer") }
            } else {
                Text("No timer running", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { vm.startTimer(null, null) }, modifier = Modifier.fillMaxWidth()) { Text("Start timer") }
            }
        }
    }
    val recent = tracker?.recent.orEmpty()
    if (recent.isEmpty()) {
        FeatureEmpty("No tracked time yet.")
    } else {
        recent.take(20).forEach { entry ->
            FeatureCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Timer, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.taskTitle ?: entry.activityTitle ?: "Tracked session", style = MaterialTheme.typography.bodyLarge)
                        Text(formatDate(entry.startedAt?.substringBefore('T')), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(formatDuration(entry.durationSeconds), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

// ---- quick capture -------------------------------------------------------------------

@Composable
internal fun QuickCaptureScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit) = FeaturePage {
    FeatureHeading("Quick capture", "Catch a thought now, organise it later")
    if (state.captures.isEmpty()) {
        FeatureEmpty("Nothing captured yet. Use quick capture to park an idea.")
    } else {
        state.captures.forEachIndexed { index, item ->
            StaggeredReveal(index) { CaptureCard(item, vm) }
        }
    }
    OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("Capture an item") }
}

@Composable
private fun CaptureCard(item: QuickCaptureItemDto, vm: AppViewModel) {
    var menuOpen by remember { mutableStateOf(false) }
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        item.type?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Note",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (item.converted) {
                    AssistChip(onClick = {}, label = { Text("→ ${item.convertedType ?: "Organised"}") })
                } else {
                    Box {
                        TextButton(onClick = { menuOpen = true }) { Text("Organise") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            listOf("TASK", "GOAL", "JOURNAL", "LEARNING", "KNOWLEDGE").forEach { target ->
                                DropdownMenuItem(
                                    text = { Text(target.lowercase().replaceFirstChar { it.uppercase() }) },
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
            item.details?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---- weekly plan ----------------------------------------------------------------------

@Composable
internal fun WeeklyPlanScreen(state: AppState, vm: AppViewModel, onSave: () -> Unit) = FeaturePage {
    val plan = state.weeklyPlan
    FeatureHeading("Weekly plan", "Priorities, allocation and the week in review")
    if (plan == null) {
        FeatureEmpty("Loading your week…")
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FeatureStat("Completed", (plan.review?.completedTasks ?: 0).toString(), Modifier.weight(1f), highlight = true)
        FeatureStat("Remaining", (plan.review?.unfinishedTasks ?: 0).toString(), Modifier.weight(1f))
        FeatureStat("Focus", "${plan.review?.focusMinutes ?: 0}m", Modifier.weight(1f))
    }
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Priorities", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(plan.priorities?.takeIf { it.isNotBlank() } ?: "Not set yet", style = MaterialTheme.typography.bodyLarge)
            Text("Reflection", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(plan.reflection?.takeIf { it.isNotBlank() } ?: "Not set yet", style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Target tasks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(plan.targetTasks.toString(), style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.weight(1f)) {
                    Text("Planned focus", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${plan.plannedFocusMinutes}m", style = MaterialTheme.typography.titleLarge)
                }
            }
            if (plan.editable) {
                TextButton(onClick = onSave) { Text("Edit this week") }
            }
        }
    }
    if (plan.allocations.isNotEmpty()) {
        FeatureCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Scheduled this week", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                plan.allocations.forEach { allocation ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(allocation.taskTitle ?: "Task", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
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
    FeatureHeading("Learning", "Paths, topics and practice time")
    if (state.learningPaths.isEmpty()) {
        FeatureEmpty("No learning paths yet. Start one to track your progress.")
    } else {
        state.learningPaths.forEachIndexed { index, path ->
            StaggeredReveal(index) { LearningPathCard(path, vm) }
        }
    }
    OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("New learning path") }
}

@Composable
private fun LearningPathCard(path: LearningPathDto, vm: AppViewModel) {
    var expanded by rememberSaveable(path.id) { mutableStateOf(false) }
    var addingTopic by remember { mutableStateOf(false) }
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(path.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        listOfNotNull(path.status?.lowercase()?.replaceFirstChar { it.uppercase() }, path.category).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text("${path.progress}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            LinearProgressIndicator(
                progress = { (path.progress.coerceIn(0, 100)) / 100f },
                modifier = Modifier.fillMaxWidth()
            )
            AnimatedVisibility(
                visible = expanded,
                enter = TandemMotion.expand(),
                exit = TandemMotion.collapse()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    path.description?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    if (path.topics.isEmpty()) {
                        Text("No topics yet.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        path.topics.forEach { topic ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(topic.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                topic.practicedMinutes.takeIf { it > 0 }?.let {
                                    Text("${it}m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = {
                                    vm.updateLearningTopic(
                                        path.id,
                                        topic.id,
                                        com.tandem.mobile.data.LearningTopicUpdate(
                                            status = if (topic.status == "COMPLETED") "IN_PROGRESS" else "COMPLETED",
                                            practicedMinutes = topic.practicedMinutes,
                                            notes = topic.notes
                                        )
                                    )
                                }) { Text(if (topic.status == "COMPLETED") "Reopen" else "Done") }
                            }
                        }
                    }
                    TextButton(onClick = { addingTopic = true }) { Text("Add topic") }
                }
            }
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Collapse" else "Open") }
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
    FeatureHeading("Achievements", "Badges earned across your workspace")
    if (summary == null) {
        FeatureEmpty("Loading achievements…")
        return@FeaturePage
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FeatureStat("Unlocked", "${summary.unlocked}/${summary.total}", Modifier.weight(1f), highlight = true)
        FeatureStat("Current streak", (summary.streak?.current ?: 0).toString(), Modifier.weight(1f))
        FeatureStat("Best streak", (summary.streak?.longest ?: 0).toString(), Modifier.weight(1f))
    }
    summary.achievements.forEachIndexed { index, badge ->
        StaggeredReveal(index) {
        FeatureCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(
                        if (badge.earned) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.EmojiEvents,
                        null,
                        tint = if (badge.earned) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(badge.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        badge.description ?: badge.code,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    badge.earnedAt?.let {
                        Text("Earned ${formatDate(it.substringBefore('T'))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        }
    }
}

// ---- challenges ----------------------------------------------------------------------------

@Composable
internal fun ChallengesScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit) = FeaturePage {
    FeatureHeading("Challenges", "Shared targets for you and your partner")
    if (state.challenges.isEmpty()) {
        FeatureEmpty("No challenges yet. Start one to work towards a target together.")
    } else {
        state.challenges.forEachIndexed { index, challenge ->
            StaggeredReveal(index) { ChallengeCard(challenge, vm) }
        }
    }
    OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("New challenge") }
}

@Composable
private fun ChallengeCard(challenge: ChallengeDto, vm: AppViewModel) {
    val progress by animateFloatAsState(
        targetValue = if (challenge.targetValue <= 0) 0f else (challenge.progress.toFloat() / challenge.targetValue).coerceIn(0f, 1f),
        animationSpec = tween(320),
        label = "challengeProgress"
    )
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(challenge.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            challenge.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${challenge.progress}${challenge.unit?.let { " $it" } ?: ""} of ${challenge.targetValue}",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (challenge.joined) {
                    TextButton(onClick = {
                        vm.updateChallengeProgress(challenge.id, (challenge.progress + 1).coerceAtMost(challenge.targetValue))
                    }) { Text("+1") }
                } else {
                    TextButton(onClick = { vm.joinChallenge(challenge.id) }) { Text("Join") }
                }
            }
        }
    }
}

// ---- calendar -------------------------------------------------------------------

/** One calendar entry flattened for display, with its type colour. */
private data class CalendarDisplayEntry(
    val kind: String,
    val title: String,
    val startTime: String?,
    val endTime: String?,
    val ownerName: String?
)

private fun calendarEntries(day: CalendarDayDto): List<CalendarDisplayEntry> {
    val entries = mutableListOf<CalendarDisplayEntry>()
    listOf(day.mine, day.shared).forEach { summary ->
        summary?.classes.orEmpty().forEach {
            entries += CalendarDisplayEntry("Class", it.title, it.startTime, it.endTime, it.ownerName)
        }
        summary?.activities.orEmpty().forEach {
            entries += CalendarDisplayEntry("Activity", it.title, it.startTime, it.endTime, it.ownerName)
        }
        summary?.tasks.orEmpty().forEach {
            entries += CalendarDisplayEntry("Task", it.title, it.startTime, it.endTime, it.ownerName)
        }
        summary?.goals.orEmpty().forEach {
            entries += CalendarDisplayEntry("Goal", it.title, it.startTime, it.endTime, it.ownerName)
        }
    }
    return entries.sortedBy { it.startTime ?: "99:99" }
}

@Composable
private fun calendarKindColor(kind: String): Color = when (kind) {
    "Class" -> Color(0xFF3EC5F7)
    "Activity" -> Color(0xFF6E63D6)
    "Task" -> Color(0xFF17B97B)
    else -> Color(0xFFE8613C)
}

/**
 * The calendar workspace: Month, Week and Agenda over the same month data.
 *
 * <p>Entry types are colour-graded (class sky, activity indigo, task mint, goal
 * ember) with a legend, today carries a ring, the selected day a gradient, and
 * tapping a day springs its entries up in a bottom sheet. Adding an event reuses
 * the existing planner editor callbacks, so no API surface changes.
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
    FeaturePage {
        FeatureHeading("Calendar", "Your schedule and everything shared with you")
        FeatureChipRow(
            listOf("Month", "Week", "Agenda"),
            view,
            onSelect = { view = it }
        )
        if (month == null) {
            FeatureEmpty("Loading the calendar…")
        } else {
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
                },
                onToday = {
                    val today = month.today.take(10)
                    selectedDate = today
                    vm.calendarMonth(today)
                }
            )
            CalendarLegend()
            when (view) {
                "Week" -> CalendarWeekView(month, selectedDate) { day ->
                    selectedDate = day.date.take(10)
                    sheetDate = day.date.take(10)
                }
                "Agenda" -> CalendarAgendaView(month, selectedDate) { day ->
                    selectedDate = day.date.take(10)
                    sheetDate = day.date.take(10)
                }
                else -> CalendarMonthGrid(month, selectedDate) { day ->
                    selectedDate = day.date.take(10)
                    sheetDate = day.date.take(10)
                }
            }
            if (canCreate) {
                Button(
                    onClick = {
                        val date = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
                        onAddAt(date, LocalTime.of(9, 0))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Add event on ${formatDate(selectedDate)}") }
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

@Composable
private fun CalendarMonthHeader(
    month: CalendarMonthDto,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit
) {
    val label = runCatching {
        java.time.YearMonth.parse(month.month.take(7))
            .format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
    }.getOrDefault(month.month)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onPrevious) { Text("‹ Prev") }
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        TextButton(onClick = onToday) { Text("Today") }
        TextButton(onClick = onNext) { Text("Next ›") }
    }
}

@Composable
private fun CalendarLegend() {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf("Class", "Activity", "Task", "Goal").forEach { kind ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(calendarKindColor(kind))
                )
                Text(kind, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun CalendarMonthGrid(
    month: CalendarMonthDto,
    selectedDate: String,
    onSelectDay: (CalendarDayDto) -> Unit
) {
    val leadingBlanks = month.days.firstOrNull()?.date?.take(10)
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?.dayOfWeek?.value?.minus(1) ?: 0
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { label ->
                    Text(
                        label,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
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
                        CalendarCell(cell, selectedDate, Modifier.weight(1f)) {
                            if (cell != null) onSelectDay(cell)
                        }
                        dayIndex++
                    }
                }
            }
        }
    }
}

/** The week containing the selected day, one row per day with its entries. */
@Composable
private fun CalendarWeekView(
    month: CalendarMonthDto,
    selectedDate: String,
    onSelectDay: (CalendarDayDto) -> Unit
) {
    val selected = runCatching { LocalDate.parse(selectedDate) }.getOrDefault(LocalDate.now())
    val monday = selected.minusDays((selected.dayOfWeek.value - 1).toLong())
    val byDate = month.days.associateBy { it.date.take(10) }
    (0L..6L).forEach { offset ->
        val date = monday.plusDays(offset)
        val day = byDate[date.toString()]
        StaggeredReveal(offset.toInt()) {
            FeatureCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { if (day != null) onSelectDay(day) }
                        .padding(LocalTandemSpacing.current.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        date.format(DateTimeFormatter.ofPattern("EEEE d MMM", Locale.getDefault())),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (day?.today == true) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (day?.today == true) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                    )
                    val entries = day?.let { calendarEntries(it) }.orEmpty()
                    if (entries.isEmpty()) {
                        Text(
                            "Nothing scheduled",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        entries.forEach { entry -> CalendarEntryLine(entry) }
                    }
                }
            }
        }
    }
}

/** Every day with entries, grouped in date order. */
@Composable
private fun CalendarAgendaView(
    month: CalendarMonthDto,
    selectedDate: String,
    onSelectDay: (CalendarDayDto) -> Unit
) {
    val daysWithEntries = month.days.filter { calendarEntries(it).isNotEmpty() }
    if (daysWithEntries.isEmpty()) {
        FeatureEmpty("Nothing scheduled this month yet.")
        return
    }
    daysWithEntries.forEachIndexed { index, day ->
        StaggeredReveal(index) {
            FeatureCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSelectDay(day) }
                        .padding(LocalTandemSpacing.current.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        formatDate(day.date) + if (day.today) " · Today" else "",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    calendarEntries(day).forEach { entry -> CalendarEntryLine(entry) }
                }
            }
        }
    }
}

@Composable
private fun CalendarEntryLine(entry: CalendarDisplayEntry) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(width = 4.dp, height = 22.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(calendarKindColor(entry.kind))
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
    canCreate: Boolean,
    onDismiss: () -> Unit,
    onAdd: () -> Unit
) {
    val entries = calendarEntries(day)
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
                    entries.forEach { entry -> CalendarEntryLine(entry) }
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
    FeatureHeading("Calendar", "Everything scheduled in one month")
    if (month == null) {
        FeatureEmpty("Loading the calendar…")
        return@FeaturePage
    }
    CalendarLegend()
    CalendarMonthGrid(month, state.calendarDate) { day -> vm.calendarMonth(day.date.take(10)) }
    month.days.filter { it.today || calendarEntries(it).isNotEmpty() }.take(40).forEach { day ->
        CalendarDayRow(day)
    }
}

@Composable
private fun CalendarCell(
    day: CalendarDayDto?,
    selectedDate: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val entries = day?.let { calendarEntries(it) }.orEmpty()
    val selected = day != null && day.date.take(10) == selectedDate
    val gradient = Brush.linearGradient(
        listOf(Color(0xFF014B8C), Color(0xFF0B9CE8), Color(0xFF48CBF9))
    )
    Box(
        modifier
            .height(46.dp)
            .padding(2.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(
                when {
                    selected -> Modifier.background(gradient)
                    day?.today == true -> Modifier.background(
                        MaterialTheme.colorScheme.primaryContainer
                    )
                    entries.isNotEmpty() -> Modifier.background(
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    else -> Modifier
                }
            )
            .then(
                if (day?.today == true && !selected) {
                    Modifier.background(Color.Transparent)
                } else Modifier
            )
            .clickable(enabled = day != null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                day?.date?.takeLast(2)?.toIntOrNull()?.toString() ?: "",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (day?.today == true || selected) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    selected -> Color.White
                    day?.today == true -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
            if (entries.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    entries.map { it.kind }.distinct().take(4).forEach { kind ->
                        Box(
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (selected) Color.White else calendarKindColor(kind))
                        )
                    }
                    if (entries.size > 4) {
                        Text(
                            "+${entries.size - 4}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayRow(day: CalendarDayDto) {
    FeatureCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(formatDate(day.date), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            calendarEntries(day).forEach { entry -> CalendarEntryLine(entry) }
        }
    }
}

// ---- study notebook -----------------------------------------------------------------------------

@Composable
internal fun StudyNotebookScreen(state: AppState, vm: AppViewModel, onAdd: () -> Unit) = FeaturePage {
    FeatureHeading("Study notebook", "Daily pages and topics")
    if (state.studyNotebooks.isEmpty()) {
        FeatureEmpty("No notebooks yet. Create one to start tracking study topics.")
    } else {
        state.studyNotebooks.forEachIndexed { index, notebook ->
            StaggeredReveal(index) {
            FeatureCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(notebook.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { vm.openNotebook(notebook.id) }) { Text("Open") }
                }
            }
        }
        }
    }
    OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("New notebook") }
    if (state.selectedNotebookId != null) {
        FeatureCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(LocalTandemSpacing.current.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pages", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (state.studyPages.isEmpty()) {
                    Text("No pages yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.studyPages.forEach { page -> StudyPageRow(page, vm) }
                TextButton(onClick = { vm.createStudyPage(state.selectedNotebookId!!, LocalDate.now().toString()) }) { Text("Add today's page") }
            }
        }
    }
}

@Composable
private fun StudyPageRow(page: StudyPageRevisionDto, vm: AppViewModel) {
    FeatureCard(Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(formatDate(page.page.date), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("rev ${page.version}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            page.page.topics.forEach { topic ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(topic.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    val completed = topic.history.lastOrNull()?.action == "COMPLETE"
                    TextButton(onClick = {
                        vm.transitionStudyTopic(page.page.id, topic.id, page.version, if (completed) "REOPEN" else "COMPLETE")
                    }) { Text(if (completed) "Reopen" else "Done") }
                }
            }
        }
    }
}
