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
data class StudyNotebookDto(val id: String, val title: String)
