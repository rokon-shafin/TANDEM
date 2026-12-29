package com.tandem.mobile.notifications

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.util.UUID

/**
 * SUPERSEDED is a tombstone: the user explicitly rescheduled or reopened the
 * item after tapping Done, so this operation must never be submitted again.
 * It is kept (briefly) so a worker that is already running, queued legacy
 * work, or a duplicate Done tap can tell the old operation apart from a new
 * completion cycle instead of resurrecting it.
 */
enum class CompletionState { PENDING, FAILED, SYNCED, SUPERSEDED }

data class CompletionTarget(val account: Long, val key: String, val date: String?) {
    companion object {
        fun create(account: Long, key: String, date: String?): CompletionTarget? {
            val source = reminderSource(key) ?: return null
            if (account <= 0 || (source.first == "planner" && date.isNullOrBlank())) return null
            return CompletionTarget(account, key, date?.takeIf { it.isNotBlank() })
        }
    }
}

data class ReminderCompletion(
    val target: CompletionTarget,
    val operationId: String,
    val state: CompletionState = CompletionState.PENDING,
    val failureCode: Int? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * The backing store must commit synchronously before any alarm is cancelled.
 *
 * A corrupt or incompatible payload must never crash startup, boot recovery,
 * alarm firing/scheduling or settings: [all] validates the stored schema
 * field by field (Gson reflection would silently produce nulls in non-null
 * fields), quarantines a bounded copy of a bad payload, resets the ledger to
 * a safe empty state and returns empty instead of throwing. Valid records
 * written by this app are preserved exactly.
 */
class CompletionLedger(
    private val read: () -> String?,
    private val write: (String) -> Unit,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    /** Receives a bounded copy of a corrupt payload; must not throw. */
    private val quarantine: (String) -> Unit = {}
) {
    private val gson = Gson()

    @Synchronized
    fun all(): List<ReminderCompletion> {
        val raw = try {
            read()
        } catch (_: Exception) {
            // E.g. the stored value changed type: reset rather than crash.
            recoverFromCorruption(null)
            return emptyList()
        } ?: return emptyList()
        return try {
            parseRecords(raw)
        } catch (_: Exception) {
            recoverFromCorruption(raw)
            emptyList()
        }
    }

    /** Best-effort quarantine + reset; recovery itself never throws. */
    private fun recoverFromCorruption(raw: String?) {
        runCatching { quarantine(raw?.take(MAX_QUARANTINE_CHARS).orEmpty()) }
        runCatching { write("[]") }
    }

    private fun parseRecords(raw: String): List<ReminderCompletion> {
        require(raw.length <= MAX_PAYLOAD_CHARS) { "completion payload too large" }
        val root = JsonParser.parseString(raw)
        require(root.isJsonArray) { "completion payload is not a list" }
        val array = root.asJsonArray
        require(array.size() <= MAX_RECORDS) { "too many completion records" }
        val records = array.map { parseRecord(it) }
        require(records.distinctBy { it.operationId }.size == records.size) { "duplicate operation" }
        require(records.distinctBy { it.target }.size == records.size) { "duplicate target" }
        return records
    }

    private fun parseRecord(element: JsonElement): ReminderCompletion {
        val obj = element.asObject()
        require(obj.keySet() - RECORD_FIELDS == emptySet<String>()) { "unknown completion field" }
        val targetObj = obj.required("target").asObject()
        require(targetObj.keySet() - TARGET_FIELDS == emptySet<String>()) { "unknown target field" }
        val account = targetObj.required("account").asLongExact()
        val key = targetObj.required("key").asBoundedString(MAX_KEY_CHARS)
        val date = targetObj.optionalString("date", MAX_DATE_CHARS)
        val target = CompletionTarget.create(account, key, date)
        // Reject anything create() would normalise away (blank date, bad key).
        require(target != null && target == CompletionTarget(account, key, date)) { "invalid target" }
        val operationId = obj.required("operationId").asBoundedString(MAX_ID_CHARS)
        require(operationId.isNotBlank()) { "blank operation" }
        val state = CompletionState.valueOf(obj.required("state").asBoundedString(MAX_STATE_CHARS))
        val failureCode = obj.get("failureCode")?.takeUnless { it.isJsonNull }?.asIntExact()
        val updatedAtMillis = obj.required("updatedAtMillis").asLongExact()
        require(updatedAtMillis >= 0) { "invalid updatedAtMillis" }
        return ReminderCompletion(target, operationId, state, failureCode, updatedAtMillis)
    }

    private fun JsonElement.asObject(): JsonObject {
        require(isJsonObject) { "expected object" }
        return asJsonObject
    }

    private fun JsonObject.required(name: String): JsonElement {
        val value = get(name)
        require(value != null && !value.isJsonNull) { "missing $name" }
        return value
    }

    private fun JsonObject.optionalString(name: String, maxChars: Int): String? {
        val value = get(name) ?: return null
        if (value.isJsonNull) return null
        return value.asBoundedString(maxChars)
    }

    private fun JsonElement.asBoundedString(maxChars: Int): String {
        require(isJsonPrimitive && asJsonPrimitive.isString) { "expected string" }
        return asString.also { require(it.length <= maxChars) { "string too long" } }
    }

    private fun JsonElement.asLongExact(): Long {
        require(isJsonPrimitive && asJsonPrimitive.isNumber) { "expected number" }
        // Reject fractions/exponents and values Gson would coerce from strings.
        return asString.toLongOrNull() ?: throw IllegalArgumentException("expected integer")
    }

    private fun JsonElement.asIntExact(): Int {
        require(isJsonPrimitive && asJsonPrimitive.isNumber) { "expected number" }
        return asString.toIntOrNull() ?: throw IllegalArgumentException("expected integer")
    }

    @Synchronized
    fun begin(target: CompletionTarget): ReminderCompletion {
        val records = all()
        val existing = records.firstOrNull { it.target == target }
        // A superseded tombstone starts a new completion cycle with a fresh
        // operation ID; pending/failed/synced records are reused so normal
        // Done retries stay idempotent when nothing was rescheduled.
        if (existing != null && existing.state != CompletionState.SUPERSEDED) return existing
        val fresh = ReminderCompletion(target, newId())
        save(records.filterNot { it.target == target } + fresh)
        return fresh
    }

    @Synchronized
    fun findByTarget(target: CompletionTarget): ReminderCompletion? =
        all().firstOrNull { it.target == target }

    /**
     * Explicit reschedule/reopen of one occurrence: tombstone its completion
     * in every state (pending, failed or synced) so the old operation can
     * neither suppress a new alert nor complete the new occurrence.
     * Returns the records that changed, so callers can cancel their work.
     */
    @Synchronized
    fun supersede(target: CompletionTarget): List<ReminderCompletion> =
        supersedeMatching { it.target == target }

    /**
     * Explicit reschedule of a whole item (its date/time moved, so the old
     * occurrence date no longer identifies it): tombstone every completion
     * for this account and item key, whatever date it was recorded under.
     */
    @Synchronized
    fun supersedeItem(account: Long, key: String): List<ReminderCompletion> =
        supersedeMatching { it.target.account == account && it.target.key == key }

    private fun supersedeMatching(matches: (ReminderCompletion) -> Boolean): List<ReminderCompletion> {
        val records = all()
        val changed = records.filter { matches(it) && it.state != CompletionState.SUPERSEDED }
            .map { it.copy(state = CompletionState.SUPERSEDED, failureCode = null, updatedAtMillis = System.currentTimeMillis()) }
        if (changed.isEmpty()) return emptyList()
        val byId = changed.associateBy { it.operationId }
        save(records.map { byId[it.operationId] ?: it })
        return changed
    }

    @Synchronized
    fun find(id: String): ReminderCompletion? = all().firstOrNull { it.operationId == id }

    @Synchronized
    fun transition(id: String, state: CompletionState, code: Int? = null): ReminderCompletion? {
        val records = all()
        val old = records.firstOrNull { it.operationId == id } ?: return null
        // A superseded operation is final: a worker that was already in
        // flight when the user rescheduled/reopened must not resurrect it.
        if (old.state == CompletionState.SUPERSEDED) return old
        val updated = old.copy(state = state, failureCode = code, updatedAtMillis = System.currentTimeMillis())
        save(records.map { if (it.operationId == id) updated else it })
        return updated
    }

    @Synchronized
    fun forgetSynced(target: CompletionTarget) {
        val records = all()
        val kept = records.filterNot { it.target == target && it.state == CompletionState.SYNCED }
        if (kept.size != records.size) save(kept)
    }

    /** Only an unsent completion suppresses alerts; synced/superseded never do. */
    @Synchronized
    fun suppresses(target: CompletionTarget): Boolean =
        all().any {
            it.target == target &&
                (it.state == CompletionState.PENDING || it.state == CompletionState.FAILED)
        }

    /** Retain short receipts/tombstones, then discard synchronized and superseded records. */
    @Synchronized
    fun pruneSynced(now: Long = System.currentTimeMillis()) {
        val records = all()
        val kept = records.filterNot {
            (it.state == CompletionState.SYNCED || it.state == CompletionState.SUPERSEDED) &&
                now - it.updatedAtMillis > 86_400_000L
        }
        if (kept.size != records.size) save(kept)
    }

    private fun save(records: List<ReminderCompletion>) = write(gson.toJson(records))

    private companion object {
        const val MAX_PAYLOAD_CHARS = 262_144
        const val MAX_QUARANTINE_CHARS = 8_192
        const val MAX_RECORDS = 1_000
        const val MAX_KEY_CHARS = 128
        const val MAX_DATE_CHARS = 32
        const val MAX_ID_CHARS = 128
        const val MAX_STATE_CHARS = 32
        val RECORD_FIELDS = setOf("target", "operationId", "state", "failureCode", "updatedAtMillis")
        val TARGET_FIELDS = setOf("account", "key", "date")
    }
}

object ReminderCompletionStore {
    private const val PREFS = "tandem_reminder_completions_v1"
    private const val KEY = "records"
    private const val QUARANTINE_KEY = "records_quarantine_v1"
    @Volatile private var instance: CompletionLedger? = null

    fun ledger(context: Context): CompletionLedger = instance ?: synchronized(this) {
        instance ?: context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let { prefs ->
            CompletionLedger(
                read = { prefs.getString(KEY, null) },
                write = { value ->
                    check(prefs.edit().putString(KEY, value).commit()) { "Could not save completion." }
                },
                quarantine = { bounded ->
                    // Single bounded slot in the same private prefs file: the
                    // payload is not copied anywhere new or expanded, and the
                    // ledger is reset in the same commit.
                    android.util.Log.w("TandemReminderLedger", "corrupt_completion_payload_quarantined")
                    runCatching {
                        prefs.edit()
                            .putString(QUARANTINE_KEY, bounded)
                            .putString(KEY, "[]")
                            .commit()
                    }
                }
            ).also { instance = it }
        }
    }
}

internal enum class CompletionResult { SUCCESS, RETRY, FAILED, SUPERSEDED }

/** The caller supplies the persisted operation ID on every attempt, including after process death. */
internal suspend fun submitCompletion(send: suspend () -> Int): CompletionResult = try {
    when (val code = send()) {
        in 200..299 -> CompletionResult.SUCCESS
        408, 429, in 500..599 -> CompletionResult.RETRY
        else -> CompletionResult.FAILED
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: IOException) {
    CompletionResult.RETRY
} catch (_: Exception) {
    CompletionResult.FAILED
}


internal fun CompletionTarget.matches(reminder: StoredWorkReminder): Boolean =
    CompletionTarget.create(reminder.accountId, reminder.itemKey, reminder.occurrenceDate) == this

/** Commit before cancellation and enqueue. Repeated calls reuse the same operation. */
internal fun queueCompletion(
    ledger: CompletionLedger, target: CompletionTarget,
    cancel: (CompletionTarget) -> Unit, enqueue: (String) -> Unit, failed: (String) -> Unit
) {
    ledger.pruneSynced()
    val record = ledger.begin(target)
    if (record.state != CompletionState.SYNCED) cancel(target)
    when (record.state) {
        CompletionState.PENDING -> enqueue(record.operationId)
        CompletionState.FAILED -> failed(record.operationId)
        // begin() replaces a superseded tombstone, so this is unreachable;
        // kept so the state machine stays exhaustive.
        CompletionState.SYNCED, CompletionState.SUPERSEDED -> Unit
    }
}

/**
 * Apply a delivery result to the durable record before reporting it to the worker.
 *
 * The record is rechecked immediately before submitting: if the user
 * explicitly rescheduled or reopened the item after this attempt was queued
 * (the record is superseded, gone, or no longer pending), nothing is sent, so
 * the old operation cannot complete the new occurrence. If it is superseded
 * while a submission is in flight, the result is SUPERSEDED rather than
 * SUCCESS/FAILED, so the worker does not cancel the new alert or offer a
 * retry for the old operation.
 */
internal suspend fun completionAttempt(
    ledger: CompletionLedger, id: String, send: suspend () -> Int
): CompletionResult {
    val current = ledger.find(id)
    if (current == null || current.state != CompletionState.PENDING) {
        return CompletionResult.SUPERSEDED
    }
    var code: Int? = null
    val result = submitCompletion { send().also { code = it } }
    val after = when (result) {
        CompletionResult.SUCCESS -> ledger.transition(id, CompletionState.SYNCED)
        CompletionResult.FAILED -> ledger.transition(id, CompletionState.FAILED, code)
        CompletionResult.RETRY, CompletionResult.SUPERSEDED -> ledger.find(id)
    }
    return if (after == null || after.state == CompletionState.SUPERSEDED) {
        CompletionResult.SUPERSEDED
    } else {
        result
    }
}

/**
 * Explicit reschedule/reopen of a whole item: tombstone its old completion in
 * every state and cancel each affected operation's queued work, so a new
 * alert for the rescheduled item is not suppressed and the old worker cannot
 * complete it. Returns the superseded records.
 */
internal fun supersedeCompletionForItem(
    ledger: CompletionLedger, account: Long, key: String,
    cancelWork: (String) -> Unit
): List<ReminderCompletion> =
    ledger.supersedeItem(account, key).also { changed ->
        changed.forEach { cancelWork(it.operationId) }
    }

/** Explicit reopen of one planner occurrence; other occurrences are untouched. */
internal fun supersedeCompletionForOccurrence(
    ledger: CompletionLedger, target: CompletionTarget,
    cancelWork: (String) -> Unit
): List<ReminderCompletion> =
    ledger.supersede(target).also { changed ->
        changed.forEach { cancelWork(it.operationId) }
    }


/** Reconstruct work after startup or boot, including a crash before enqueue. */
internal fun recoverCompletionRecords(
    records: List<ReminderCompletion>,
    pending: (ReminderCompletion) -> Unit,
    failed: (ReminderCompletion) -> Unit,
    synced: (ReminderCompletion) -> Unit
) {
    records.forEach { record ->
        // One record failing to requeue must not block recovery of the rest;
        // it stays in the ledger and is retried on the next recovery pass.
        try {
            when (record.state) {
                CompletionState.PENDING -> pending(record)
                CompletionState.FAILED -> failed(record)
                // Superseded work is never requeued; like a synced receipt it
                // only needs its retry notification cleared.
                CompletionState.SYNCED, CompletionState.SUPERSEDED -> synced(record)
            }
        } catch (_: Exception) {
            // Isolated per record; see above.
        }
    }
}

/**
 * Runs startup/boot recovery steps independently: a failure in one step
 * (e.g. the completion ledger) must never block work-alarm restore or
 * location-sharing resumption. Failures are reported by step name only.
 */
internal fun runIsolatedRecoverySteps(
    steps: List<Pair<String, () -> Unit>>,
    onFailure: (String, Exception) -> Unit = { _, _ -> }
) {
    steps.forEach { (name, step) ->
        try {
            step()
        } catch (failure: Exception) {
            runCatching { onFailure(name, failure) }
        }
    }
}
