package com.tandem.mobile.data

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps one operation id per user action across retries.
 *
 * The server deduplicates API writes by `X-Service-Operation-ID`, but that
 * only helps if a retry of the same action sends the same id. Generating a
 * fresh UUID per call defeated it: a create that timed out after the server
 * committed, then was retried by re-tapping, arrived as a brand-new
 * operation and inserted a duplicate.
 *
 * Callers key an action by everything that identifies it (endpoint plus the
 * request values). The first attempt mints an id; while the outcome is
 * unknown (network failure, cancellation, 5xx, or the server reporting the
 * operation still in progress) the entry stays, so the retry reuses the id
 * and the server replays the original result. Once the outcome is definite
 * (success, or a 4xx the server rejected without executing) the entry is
 * cleared, so deliberately repeating the same action later is a new
 * operation with a new id.
 *
 * Entries also remember when the action started, for request bodies that
 * embed a timestamp (notification snooze): a retry must send a byte-identical
 * body or the server treats the reused id as a different request.
 *
 * In-memory only: if the process dies after the server committed but before
 * the response arrived, the next launch mints a new id. That window is the
 * same one the rest of the client's retry behaviour already has.
 */
class PendingOperations(
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val nowMillis: () -> Long = { System.currentTimeMillis() }
) {
    data class Pending(val operationId: String, val startedAtMillis: Long)

    private val pending = ConcurrentHashMap<String, Pending>()

    /** The pending entry for [key], minting one on the first attempt. */
    fun begin(key: String): Pending =
        pending.computeIfAbsent(key) { Pending(newId(), nowMillis()) }

    /** Forgets [key] if it still holds [entry]; a newer action is left alone. */
    fun finish(key: String, entry: Pending) {
        pending.remove(key, entry)
    }

    internal fun size(): Int = pending.size
}
