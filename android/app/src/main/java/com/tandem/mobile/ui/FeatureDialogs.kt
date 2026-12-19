package com.tandem.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tandem.mobile.data.ChallengeCreate
import com.tandem.mobile.data.KnowledgeCreate
import com.tandem.mobile.data.LearningPathCreate
import com.tandem.mobile.data.WeeklyPlanDto
import com.tandem.mobile.data.WeeklyPlanSave
import java.time.LocalDate

/**
 * Editor dialogs for the modules that the phone client added to close the web/mobile gap.
 * Each one collects the minimum the server needs and hands a typed request back to the caller.
 */

@Composable
internal fun KnowledgeEditorDialog(onDismiss: () -> Unit, onSave: (KnowledgeCreate) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("NOTE") }
    var category by rememberSaveable { mutableStateOf("General") }
    var tags by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New knowledge note") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(content, { content = it }, label = { Text("Content") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                FeatureChipRow(
                    listOf("NOTE", "CODE", "LINK", "BOOK_NOTE", "REFERENCE"),
                    type,
                    labelFor = { it.lowercase().replace('_', ' ').replaceFirstChar { c -> c.uppercase() } },
                    onSelect = { type = it }
                )
                OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(tags, { tags = it }, label = { Text("Tags (comma separated)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(url, { url = it }, label = { Text("Link (https://…)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        KnowledgeCreate(
                            title = title,
                            content = content.takeIf { it.isNotBlank() },
                            type = type,
                            category = category.takeIf { it.isNotBlank() },
                            tags = tags.takeIf { it.isNotBlank() },
                            url = url.takeIf { it.isNotBlank() }
                        )
                    )
                },
                enabled = title.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun QuickCaptureEditorDialog(onDismiss: () -> Unit, onSave: (String, String, String?) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var details by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("NOTE") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick capture") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(details, { details = it }, label = { Text("Details") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                FeatureChipRow(
                    listOf("TASK", "IDEA", "REMINDER", "NOTE", "LEARNING", "PROJECT"),
                    type,
                    labelFor = { it.lowercase().replaceFirstChar { c -> c.uppercase() } },
                    onSelect = { type = it }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(type, title, details.takeIf { it.isNotBlank() }) }, enabled = title.isNotBlank()) { Text("Capture") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun WeeklyPlanEditorDialog(plan: WeeklyPlanDto?, onDismiss: () -> Unit, onSave: (WeeklyPlanSave) -> Unit) {
    var priorities by rememberSaveable { mutableStateOf(plan?.priorities.orEmpty()) }
    var reflection by rememberSaveable { mutableStateOf(plan?.reflection.orEmpty()) }
    var nextWeekNotes by rememberSaveable { mutableStateOf(plan?.nextWeekNotes.orEmpty()) }
    var targetTasks by rememberSaveable { mutableStateOf((plan?.targetTasks ?: 0).toString()) }
    var plannedFocus by rememberSaveable { mutableStateOf((plan?.plannedFocusMinutes ?: 0).toString()) }
    val weekStart = plan?.weekStart ?: LocalDate.now().with(java.time.DayOfWeek.MONDAY).toString()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Plan this week") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(priorities, { priorities = it }, label = { Text("Top priorities") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(reflection, { reflection = it }, label = { Text("Reflection") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(nextWeekNotes, { nextWeekNotes = it }, label = { Text("Notes for next week") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(targetTasks, { targetTasks = it.filter { ch -> ch.isDigit() } }, label = { Text("Target tasks") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(plannedFocus, { plannedFocus = it.filter { ch -> ch.isDigit() } }, label = { Text("Planned focus (minutes)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    WeeklyPlanSave(
                        weekStart = weekStart,
                        priorities = priorities.takeIf { it.isNotBlank() },
                        reflection = reflection.takeIf { it.isNotBlank() },
                        nextWeekNotes = nextWeekNotes.takeIf { it.isNotBlank() },
                        targetTasks = targetTasks.toIntOrNull() ?: 0,
                        plannedFocusMinutes = plannedFocus.toIntOrNull() ?: 0
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun LearningPathEditorDialog(onDismiss: () -> Unit, onSave: (LearningPathCreate) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Learning") }
    var targetDate by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New learning path") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(targetDate, { targetDate = it }, label = { Text("Target date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        LearningPathCreate(
                            title = title,
                            description = description.takeIf { it.isNotBlank() },
                            category = category.takeIf { it.isNotBlank() },
                            startDate = LocalDate.now().toString(),
                            targetDate = targetDate.takeIf { it.isNotBlank() }
                        )
                    )
                },
                enabled = title.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun ChallengeEditorDialog(onDismiss: () -> Unit, onSave: (ChallengeCreate) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var targetValue by rememberSaveable { mutableStateOf("10") }
    var unit by rememberSaveable { mutableStateOf("") }
    var endDate by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New challenge") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(targetValue, { targetValue = it.filter { ch -> ch.isDigit() } }, label = { Text("Target") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(unit, { unit = it }, label = { Text("Unit (e.g. pages, minutes)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(endDate, { endDate = it }, label = { Text("End date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        ChallengeCreate(
                            title = title,
                            description = description.takeIf { it.isNotBlank() },
                            targetValue = targetValue.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                            unit = unit.takeIf { it.isNotBlank() },
                            startDate = LocalDate.now().toString(),
                            endDate = endDate.takeIf { it.isNotBlank() }
                        )
                    )
                },
                // The server requires a title, a unit, a positive target and an end date.
                enabled = title.isNotBlank() && unit.isNotBlank() && endDate.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun StudyNotebookEditorDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New study notebook") },
        text = { OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = {
            TextButton(onClick = { onSave(title) }, enabled = title.isNotBlank()) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
