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
