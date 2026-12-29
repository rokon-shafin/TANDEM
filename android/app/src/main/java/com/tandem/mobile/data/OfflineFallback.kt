package com.tandem.mobile.data

import java.io.IOException
import kotlinx.coroutines.CancellationException

/**
 * Offline read fallback: only a genuine network [IOException] may be served
 * from cache. Session expiry ([InvalidSessionException], itself an
 * IOException) and server errors (HttpException, not an IOException) must
 * always reach the caller so the user is sent to sign in / sees the error.
 */
internal suspend fun <T> offlineFallback(remote: suspend () -> T, cached: suspend () -> T): T =
    try {
        remote()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (expired: InvalidSessionException) {
        throw expired
    } catch (network: IOException) {
        cached()
    }

/** Cached planner rows for one requested date only. */
internal fun plannerForDate(rows: List<PlannerDto>, date: String): List<PlannerDto> =
    rows.filter { it.date == date }.distinctBy { "${it.id}:${it.date}" }

/** Cached planner rows inside the requested ISO date range, deduped. */
internal fun plannerForRange(rows: List<PlannerDto>, from: String, to: String): List<PlannerDto> =
    rows.filter { it.date in from..to }.distinctBy { "${it.id}:${it.date}" }

internal fun taskMatches(task: TaskDto, query: String, status: String?): Boolean {
    val term = query.trim()
    return (status.isNullOrBlank() || task.status.equals(status.trim(), ignoreCase = true)) &&
        (term.isEmpty() || listOf(task.title, task.category, task.ownerName, task.status, task.priority)
            .any { it.contains(term, ignoreCase = true) })
}

/** Pages the available local records. Totals describe the cache, which may be incomplete. */
internal fun offlineTaskPage(rows: List<TaskDto>, query: String, status: String?, page: Int, size: Int = 30): PageDto<TaskDto> {
    require(size > 0)
    val matching = rows.distinctBy { it.ownerId to it.id }.filter { taskMatches(it, query, status) }
        .sortedWith(compareBy<TaskDto> { it.deadline == null }.thenBy { it.deadline }.thenBy { it.id })
    val safePage = page.coerceAtLeast(0)
    val offset = (safePage.toLong() * size).coerceAtMost(matching.size.toLong()).toInt()
    val items = matching.drop(offset).take(size)
    return PageDto(items, safePage, size, matching.size.toLong(), (matching.size + size - 1) / size)
}
