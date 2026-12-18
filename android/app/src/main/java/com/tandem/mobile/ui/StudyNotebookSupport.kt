package com.tandem.mobile.ui

import com.tandem.mobile.data.StudyPageRevisionDto
import com.tandem.mobile.data.StudyTopicDto
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class StudySyncState { SYNCED, PENDING, CONFLICT }

internal data class StudyTopicPresentation(
    val topic: StudyTopicDto,
    val completed: Boolean
)

internal data class StudyTopicMoveTargets(val up: Int?, val down: Int?)

internal fun studyHistoryLabel(action: String, at: String, zone: ZoneId, locale: Locale): String {
    val verb = when (action) {
        "COMPLETE" -> "Completed"
        "REOPEN" -> "Reopened"
        else -> "Updated"
    }
    val instant = runCatching { Instant.parse(at) }.getOrNull() ?: return verb
    val date = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", locale).withZone(zone).format(instant)
    return "$verb · $date"
}

/** Positions refer to the full topic list, including archived topics. */
internal fun studyTopicMoveTargets(topics: List<StudyTopicPresentation>): Map<String, StudyTopicMoveTargets> {
    val visible = topics.indices.filter { !topics[it].topic.archived }
    return visible.mapIndexed { index, position ->
        topics[position].topic.id to StudyTopicMoveTargets(visible.getOrNull(index - 1), visible.getOrNull(index + 1))
    }.toMap()
}

internal data class StudyPagePresentation(
    val pageId: String,
    val date: LocalDate,
    val zone: ZoneId,
    val revision: Long,
    val topics: List<StudyTopicPresentation>,
    val sync: StudySyncState,
    val archived: Boolean
) {
    val total: Int get() = topics.count { !it.topic.archived }
    val completed: Int get() = topics.count { !it.topic.archived && it.completed }
    val remaining: Int get() = total - completed
    val progress: Float get() = if (total == 0) 0f else completed.toFloat() / total
}

internal fun studyPagePresentation(
    revision: StudyPageRevisionDto,
    sync: StudySyncState
): StudyPagePresentation {
    require(revision.version >= 0) { "Invalid study page revision." }
    val page = revision.page
    require(page.topics.map { it.id }.distinct().size == page.topics.size) { "Duplicate study topics." }
    val topics = page.topics.map { topic ->
        var completed = false
        val operations = mutableSetOf<String>()
        topic.history.forEach { event ->
            require(operations.add(event.operationId)) { "Duplicate completion event." }
            val expected = if (completed) "REOPEN" else "COMPLETE"
            require(event.action == expected) { "Invalid completion history." }
            completed = !completed
        }
        StudyTopicPresentation(topic, completed)
    }
    return StudyPagePresentation(
        page.id, LocalDate.parse(page.date), ZoneId.of(page.zone), revision.version,
        topics, sync, revision.archivedAt != null
    )
}

internal sealed interface StudyPageLoadState {
    data object Loading : StudyPageLoadState
    data object Empty : StudyPageLoadState
    data class Failure(val message: String) : StudyPageLoadState
    data class Ready(val page: StudyPagePresentation, val notice: String?) : StudyPageLoadState
}

internal fun studyPageLoadState(
    revision: StudyPageRevisionDto?,
    loading: Boolean,
    error: String?,
    sync: StudySyncState
): StudyPageLoadState {
    if (revision != null) {
        val page = runCatching { studyPagePresentation(revision, sync) }.getOrNull()
            ?: return StudyPageLoadState.Failure("The study page could not be read.")
        return StudyPageLoadState.Ready(page, error?.takeIf { it.isNotBlank() })
    }
    return when {
        loading -> StudyPageLoadState.Loading
        !error.isNullOrBlank() -> StudyPageLoadState.Failure(error)
        else -> StudyPageLoadState.Empty
    }
}

internal data class StudyPlannerCardPresentation(
    val card: com.tandem.mobile.data.StudyPlannerCardDto,
    val remaining: Long,
    val progress: Float
)

internal fun studyPlannerCardsForDate(
    cards: List<com.tandem.mobile.data.StudyPlannerCardDto>,
    date: LocalDate
): List<StudyPlannerCardPresentation> = cards.mapNotNull { card ->
    val summary = card.summary
    if (summary.date != date.toString() || summary.completed < 0 || summary.total < summary.completed) null
    else StudyPlannerCardPresentation(card, summary.total - summary.completed,
        if (summary.total == 0L) 0f else (summary.completed.toDouble() / summary.total).toFloat())
}
