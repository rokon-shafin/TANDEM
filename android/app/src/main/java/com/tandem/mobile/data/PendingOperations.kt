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
 * Persisted entries survive process recreation. Keys are digests of the
 * action signature, so request contents are not stored in the ledger.
 */
class PendingOperations(
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val read: () -> Map<String, Pending> = { emptyMap() },
    private val write: (Map<String, Pending>) -> Unit = {}
) {
    data class Pending(val operationId: String, val startedAtMillis: Long)

    private val pending = read().toMutableMap()

    private fun digest(key: String): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun save() = write(pending.toMap())

    /** The pending entry is persisted before the caller submits the action. */
    @Synchronized
    fun begin(key: String): Pending {
        val now = nowMillis()
        if (pending.entries.removeAll { now - it.value.startedAtMillis > RETENTION_MILLIS }) save()
        val hashed = digest(key)
        pending[hashed]?.let { return it }
        val entry = Pending(newId(), now)
        pending[hashed] = entry
        try {
            save()
        } catch (failure: Exception) {
            pending.remove(hashed)
            throw failure
        }
        return entry
    }

    @Synchronized
    fun finish(key: String, entry: Pending) {
        val hashed = digest(key)
        if (pending[hashed] == entry) {
            pending.remove(hashed)
            try {
                save()
            } catch (failure: Exception) {
                pending[hashed] = entry
                throw failure
            }
        }
    }

    @Synchronized
    internal fun size(): Int = pending.size

    companion object {
        // Match the server's completed-operation retention window.
        const val RETENTION_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}
