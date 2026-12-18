package com.tandem.mobile.data

/** Mirrors the Study Notebook domain representation. Transport endpoints are pending. */
data class StudyCompletionDto(val operationId: String, val action: String, val at: String)
data class StudyTopicDto(
    val id: String,
    val title: String,
    val notes: String?,
    val archived: Boolean,
    val history: List<StudyCompletionDto>
)
data class StudyPageDto(
    val id: String,
    val notebookId: String,
    val date: String,
    val zone: String,
    val topics: List<StudyTopicDto>
)
data class StudyPageRevisionDto(val page: StudyPageDto, val version: Long, val archivedAt: String? = null)
data class StudyNotebookDto(val id: String, val title: String, val archivedAt: String? = null)
data class StudyPlannerSummaryDto(
    val pageId: String, val notebookId: String, val date: String, val completed: Long, val total: Long
)
data class StudyPlannerTopicDto(val id: String, val title: String, val completed: Boolean)
data class StudyPlannerCardDto(
    val notebookTitle: String, val summary: StudyPlannerSummaryDto, val topics: List<StudyPlannerTopicDto>
)
data class StudyNotebookTitleRequest(val title: String)
data class StudyCreatePageRequest(val date: String, val zone: String)
data class StudyTopicDetailsRequest(val revision: Long, val title: String, val notes: String?)
data class StudyMoveTopicRequest(val revision: Long, val position: Int)
data class StudyTransitionRequest(val revision: Long, val operationId: String, val action: String)
data class StudyRevisionRequest(val revision: Long)
data class StudyHistoryEntryDto(val event: StudyCompletionDto, val actorId: Long)
