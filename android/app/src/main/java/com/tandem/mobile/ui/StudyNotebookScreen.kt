package com.tandem.mobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tandem.mobile.data.StudyNotebookDto
import java.time.LocalDate
import java.util.Locale

/** Presentation only. The host supplies data and handles mutations and navigation. */
@Composable
internal fun StudyNotebookList(
    notebooks: List<StudyNotebookDto>,
    onOpen: (String) -> Unit,
    onCreate: (String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Study notebooks", style = MaterialTheme.typography.headlineMedium)
        if (notebooks.isEmpty()) Text("No notebooks yet.")
        notebooks.forEach { notebook ->
            OutlinedButton(onClick = { onOpen(notebook.id) }) {
                Text(notebook.title + if (notebook.archivedAt != null) " · Archived" else "")
            }
        }
        OutlinedTextField(value = title, onValueChange = { title = it.take(160) },
            label = { Text("Notebook title") }, singleLine = true)
        Button(enabled = title.isNotBlank(), onClick = { onCreate(title.trim()); title = "" }) {
            Text("Create notebook")
        }
    }
}

@Composable
internal fun StudyPageList(
    title: String,
    pages: List<StudyPagePresentation>,
    onOpen: (String) -> Unit,
    onCreate: (LocalDate) -> Unit,
    onBack: () -> Unit
) {
    var date by remember { mutableStateOf("") }
    val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onBack) { Text("Back") }
        Text(title, style = MaterialTheme.typography.headlineMedium)
        if (pages.isEmpty()) Text("No dated pages yet.")
        pages.forEach { page ->
            OutlinedButton(onClick = { onOpen(page.pageId) }) {
                Text("${page.date} · ${page.completed} / ${page.total}")
            }
        }
        OutlinedTextField(value = date, onValueChange = { date = it.take(10) },
            label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
        Button(enabled = parsed != null, onClick = { parsed?.let(onCreate); date = "" }) {
            Text("Add dated page")
        }
    }
}

@Composable
internal fun StudyNotebookScreen(
    page: StudyPagePresentation,
    onAdd: (String, String?) -> Unit,
    onEdit: (String, String, String?, Long) -> Unit,
    onTransition: (String, Boolean, Long) -> Unit,
    onArchive: (String, Long) -> Unit,
    onMove: (String, Int, Long) -> Unit,
    onBack: () -> Unit
) {
    var title by remember(page.pageId) { mutableStateOf("") }
    var notes by remember(page.pageId) { mutableStateOf("") }
    var editing by remember(page.pageId) { mutableStateOf<String?>(null) }
    var editTitle by remember(page.pageId) { mutableStateOf("") }
    var editNotes by remember(page.pageId) { mutableStateOf("") }
    val canChange = !page.archived && page.sync != StudySyncState.CONFLICT
    val moveTargets = remember(page.topics) { studyTopicMoveTargets(page.topics) }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(onClick = onBack) { Text("Back") }
        Text("Study page", style = MaterialTheme.typography.headlineMedium)
        if (page.archived) Text("Archived page")
        Text("${page.date} · ${page.zone.id}")
        Text("${page.completed} / ${page.total} topics completed")
        Text("${page.remaining} topics remaining")
        LinearProgressIndicator(progress = { page.progress }, modifier = Modifier.fillMaxWidth()
            .semantics { contentDescription = "Study progress" })
        when (page.sync) {
            StudySyncState.PENDING -> Text("Changes are waiting to sync.")
            StudySyncState.CONFLICT -> Text("This page has changed. Resolve the conflict before editing.")
            StudySyncState.SYNCED -> Unit
        }
        if (page.total == 0) Text("No active topics yet.")
        page.topics.forEach { item ->
            if (!item.topic.archived) {
                val targets = moveTargets.getValue(item.topic.id)
                Text(item.topic.title, style = MaterialTheme.typography.titleMedium)
                item.topic.notes?.takeIf { it.isNotBlank() }?.let { Text(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = canChange,
                        onClick = { onTransition(item.topic.id, !item.completed, page.revision) }) {
                        Text(if (item.completed) "Reopen" else "Complete")
                    }
                    OutlinedButton(enabled = canChange, onClick = {
                        editing = item.topic.id
                        editTitle = item.topic.title
                        editNotes = item.topic.notes.orEmpty()
                    }) { Text("Edit") }
                }
                if (editing == item.topic.id) {
                    OutlinedTextField(value = editTitle, onValueChange = { editTitle = it.take(160) },
                        label = { Text("Topic title") })
                    OutlinedTextField(value = editNotes, onValueChange = { editNotes = it.take(2000) },
                        label = { Text("Notes") })
                    Button(enabled = canChange && editTitle.isNotBlank(), onClick = {
                        onEdit(item.topic.id, editTitle.trim(), editNotes.takeIf { it.isNotBlank() }, page.revision)
                        editing = null
                    }) { Text("Save") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = canChange && targets.up != null,
                        onClick = { targets.up?.let { onMove(item.topic.id, it, page.revision) } }) { Text("Move up") }
                    OutlinedButton(enabled = canChange && targets.down != null,
                        onClick = { targets.down?.let { onMove(item.topic.id, it, page.revision) } }) { Text("Move down") }
                }
                OutlinedButton(enabled = canChange, onClick = { onArchive(item.topic.id, page.revision) }) {
                    Text("Archive topic")
                }
                item.topic.history.forEach {
                    Text(studyHistoryLabel(it.action, it.at, page.zone, Locale.getDefault()))
                }
            }
        }
        val archivedTopics = page.topics.filter { it.topic.archived }
        if (archivedTopics.isNotEmpty()) {
            Text("Archived topics", style = MaterialTheme.typography.titleMedium)
            archivedTopics.forEach { item ->
                Text(item.topic.title)
                item.topic.history.forEach {
                    Text(studyHistoryLabel(it.action, it.at, page.zone, Locale.getDefault()))
                }
            }
        }
        if (canChange) {
            OutlinedTextField(value = title, onValueChange = { title = it.take(160) },
                label = { Text("Topic title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = notes, onValueChange = { notes = it.take(2000) }, label = { Text("Notes") })
            Button(enabled = canChange && title.isNotBlank(), onClick = {
                onAdd(title.trim(), notes.takeIf { it.isNotBlank() })
                title = ""
                notes = ""
            }) { Text("Add topic") }
        }
    }
}

@Composable
internal fun StudyPageStateContent(
    state: StudyPageLoadState,
    onAdd: (String, String?) -> Unit,
    onEdit: (String, String, String?, Long) -> Unit,
    onTransition: (String, Boolean, Long) -> Unit,
    onArchive: (String, Long) -> Unit,
    onMove: (String, Int, Long) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit
) {
    when (state) {
        StudyPageLoadState.Loading -> Column {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text("Loading study page…")
        }
        StudyPageLoadState.Empty -> Column {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text("No study page selected.")
        }
        is StudyPageLoadState.Failure -> Column {
            OutlinedButton(onClick = onBack) { Text("Back") }
            Text(state.message)
            Button(onClick = onRetry) { Text("Retry") }
        }
        is StudyPageLoadState.Ready -> Column {
            state.notice?.let { Text(it) }
            StudyNotebookScreen(state.page, onAdd, onEdit, onTransition, onArchive, onMove, onBack)
        }
    }
}

@Composable
internal fun StudyPlannerCards(cards: List<StudyPlannerCardPresentation>) {
    if (cards.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Study pages", style = MaterialTheme.typography.titleMedium)
        cards.forEach { item ->
            Text(item.card.notebookTitle, style = MaterialTheme.typography.titleSmall)
            Text("${item.card.summary.completed} / ${item.card.summary.total} topics completed")
            Text("${item.remaining} topics remaining")
            LinearProgressIndicator(progress = { item.progress }, modifier = Modifier.fillMaxWidth()
                .semantics { contentDescription = "Study progress for ${item.card.notebookTitle}" })
            item.card.topics.forEach { topic ->
                Text("${topic.title} · ${if (topic.completed) "Completed" else "Remaining"}")
            }
        }
    }
}
