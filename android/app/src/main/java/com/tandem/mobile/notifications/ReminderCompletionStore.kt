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
 *
 * PARKED is a session boundary: logout, session expiry or an account switch
 * cancelled the queued work and parked the unsent completion. Decision
 * (privacy-safe, bounded): the record is retained for at most
 * [CompletionLedger.UNSENT_RETENTION_MILLIS] from when it was recorded, and
 * only the same account signing in again unparks and resubmits it (same
 * operation ID, so the server dedupes). It is never submitted under a
 * different account, and it expires instead of being kept indefinitely.
 * The failure code is preserved while parked, so a parked failure returns
 * as FAILED (retry offered), not as a fresh pending submission.
 */
enum class CompletionState { PENDING, FAILED, SYNCED, SUPERSEDED, PARKED }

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
        // A parked operation is likewise frozen until its own account
        // signs in again: a worker in flight across logout/expiry must not
        // mark it synced/failed under whatever session followed.
        if (old.state == CompletionState.SUPERSEDED || old.state == CompletionState.PARKED) return old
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

    /**
     * Park every unsent completion that does not belong to [keepAccount]
     * (null/0 = session ended, park all). The original timestamp and
     * failure code are preserved, so parking never extends the bounded
     * retention and a parked failure unparks back to FAILED. Returns the
     * records that changed, so callers can cancel their queued work.
     */
    @Synchronized
    fun parkNotForAccount(keepAccount: Long?): List<ReminderCompletion> {
        val records = all()
        val changed = records.filter {
            (it.state == CompletionState.PENDING || it.state == CompletionState.FAILED) &&
                it.target.account != keepAccount
        }.map { it.copy(state = CompletionState.PARKED) }
        if (changed.isEmpty()) return emptyList()
        val byId = changed.associateBy { it.operationId }
        save(records.map { byId[it.operationId] ?: it })
        return changed
    }

    /** Park one unsent completion (worker found a different/no account). */
    @Synchronized
    fun park(id: String): ReminderCompletion? {
        val records = all()
        val old = records.firstOrNull { it.operationId == id } ?: return null
        if (old.state != CompletionState.PENDING && old.state != CompletionState.FAILED) return old
        val parked = old.copy(state = CompletionState.PARKED)
        save(records.map { if (it.operationId == id) parked else it })
        return parked
    }

    /**
     * Same-account recovery: unpark only [account]'s parked completions —
     * back to FAILED when a failure code was preserved, else PENDING —
     * preserving the original timestamp so recovery cannot extend the
     * bounded retention. Other accounts' records are never touched.
     * Returns all of [account]'s records after unparking.
     */
    @Synchronized
    fun unparkForAccount(account: Long): List<ReminderCompletion> {
        if (account <= 0) return emptyList()
        val records = all()
        val updated = records.map { record ->
            if (record.target.account == account && record.state == CompletionState.PARKED) {
                record.copy(
                    state = if (record.failureCode != null) CompletionState.FAILED else CompletionState.PENDING
                )
            } else {
                record
            }
        }
        if (updated != records) save(updated)
        return updated.filter { it.target.account == account }
    }

    /** Unpark one record for its signed-in owner (e.g. Done tapped again). */
    @Synchronized
    fun unpark(id: String): ReminderCompletion? {
        val records = all()
        val old = records.firstOrNull { it.operationId == id } ?: return null
        if (old.state != CompletionState.PARKED) return old
        val restored = old.copy(
            state = if (old.failureCode != null) CompletionState.FAILED else CompletionState.PENDING
        )
        save(records.map { if (it.operationId == id) restored else it })
        return restored
    }

    /** Only an unsent completion suppresses alerts; synced/superseded never do. */
    @Synchronized
    fun suppresses(target: CompletionTarget): Boolean =
        all().any {
            it.target == target &&
                (it.state == CompletionState.PENDING || it.state == CompletionState.FAILED ||
                    it.state == CompletionState.PARKED)
        }

    /**
     * Bounded retention for every state: synced receipts and superseded
     * tombstones are kept a day; unsent completions (pending, failed or
     * parked) expire after [UNSENT_RETENTION_MILLIS] from when they were
     * recorded, so no account/item/date/operation record is kept
     * indefinitely. Returns the removed records so callers can cancel
     * their queued work and retry notifications.
     */
    @Synchronized
    fun pruneExpired(now: Long = System.currentTimeMillis()): List<ReminderCompletion> {
        val records = all()
        val removed = records.filter { record ->
            val retention = when (record.state) {
                CompletionState.SYNCED, CompletionState.SUPERSEDED -> RECEIPT_RETENTION_MILLIS
                CompletionState.PENDING, CompletionState.FAILED, CompletionState.PARKED ->
                    UNSENT_RETENTION_MILLIS
            }
            now - record.updatedAtMillis > retention
        }
        if (removed.isNotEmpty()) {
            val removedIds = removed.map { it.operationId }.toSet()
            save(records.filterNot { it.operationId in removedIds })
        }
        return removed
    }

    /** Retain short receipts/tombstones, then discard expired records. */
    @Synchronized
    fun pruneSynced(now: Long = System.currentTimeMillis()) {
        pruneExpired(now)
    }

    private fun save(records: List<ReminderCompletion>) = write(gson.toJson(records))

    companion object {
        /** Unsent (pending/failed/parked) completions expire after 7 days. */
        const val UNSENT_RETENTION_MILLIS = 7L * 86_400_000L
        /** Synced receipts and superseded tombstones are kept for a day. */
        const val RECEIPT_RETENTION_MILLIS = 86_400_000L
        private const val MAX_PAYLOAD_CHARS = 262_144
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

internal enum class CompletionResult { SUCCESS, RETRY, FAILED, SUPERSEDED, PARKED }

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
    ledger.pruneExpired()
    val begun = ledger.begin(target)
    // Done tapped again by the signed-in owner after a park (logout, then
    // same-account sign-in before recovery ran): unpark the same operation
    // instead of leaving it frozen or starting a duplicate.
    val record = if (begun.state == CompletionState.PARKED) {
        ledger.unpark(begun.operationId) ?: begun
    } else {
        begun
    }
    if (record.state != CompletionState.SYNCED) cancel(target)
    when (record.state) {
        CompletionState.PENDING -> enqueue(record.operationId)
        CompletionState.FAILED -> failed(record.operationId)
        // begin() replaces a superseded tombstone, so this is unreachable;
        // kept so the state machine stays exhaustive.
        CompletionState.SYNCED, CompletionState.SUPERSEDED, CompletionState.PARKED -> Unit
    }
}

/**
 * Apply a delivery result to the durable record before reporting it to the worker.
 *
 * The record and the signed-in account are rechecked immediately before
 * submitting: if the user explicitly rescheduled or reopened the item
 * after this attempt was queued (the record is superseded, gone, or no
 * longer pending), nothing is sent, so the old operation cannot complete
 * the new occurrence. If the session ended or a different account signed
 * in (logout, expiry or account switch while work was queued), nothing is
 * sent under the new session either: the record is parked for bounded
 * same-account recovery instead. The account is rechecked again after the
 * call, because credentials can change while it is in flight; a result
 * that raced a session change parks rather than marking the record
 * synced/failed, and the same operation ID makes the same-account
 * resubmission idempotent. If it is superseded while a submission is in
 * flight, the result is SUPERSEDED rather than SUCCESS/FAILED, so the
 * worker does not cancel the new alert or offer a retry for the old
 * operation.
 */
internal suspend fun completionAttempt(
    ledger: CompletionLedger, id: String,
    accountStillCurrent: () -> Boolean = { true },
    send: suspend () -> Int
): CompletionResult {
    val current = ledger.find(id)
    if (current == null || current.state != CompletionState.PENDING) {
        return if (current?.state == CompletionState.PARKED) {
            CompletionResult.PARKED
        } else {
            CompletionResult.SUPERSEDED
        }
    }
    if (!accountStillCurrent()) {
        ledger.park(id)
        return CompletionResult.PARKED
    }
    var code: Int? = null
    val result = submitCompletion { send().also { code = it } }
    if (!accountStillCurrent()) {
        ledger.park(id)
        return CompletionResult.PARKED
    }
    val after = when (result) {
        CompletionResult.SUCCESS -> ledger.transition(id, CompletionState.SYNCED)
        CompletionResult.FAILED -> ledger.transition(id, CompletionState.FAILED, code)
        CompletionResult.RETRY, CompletionResult.SUPERSEDED, CompletionResult.PARKED ->
            ledger.find(id)
    }
    return when {
        after == null || after.state == CompletionState.SUPERSEDED ->
            CompletionResult.SUPERSEDED
        after.state == CompletionState.PARKED -> CompletionResult.PARKED
        else -> result
    }
}

/**
 * Session boundary (logout, expiry, or a different account now signed in):
 * expire old records, park every unsent completion that does not belong
 * to [keepAccount] (null = no account, park all), and cancel the queued
 * WorkManager work and retry notification of everything parked, already
 * parked for another account, or expired — so no completion work survives
 * into the next session and an account switch cannot resurrect or submit
 * the previous account's completion. Parked records are retained only
 * within the bounded retention, for same-account recovery.
 */
internal fun parkCompletions(
    ledger: CompletionLedger, keepAccount: Long?,
    cancelWork: (String) -> Unit,
    now: Long = System.currentTimeMillis()
): List<ReminderCompletion> {
    val expired = ledger.pruneExpired(now)
    val parked = ledger.parkNotForAccount(keepAccount)
    val alreadyParked = ledger.all().filter {
        it.state == CompletionState.PARKED && it.target.account != keepAccount
    }
    (expired + parked + alreadyParked).distinctBy { it.operationId }
        .forEach { cancelWork(it.operationId) }
    return parked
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
                // only needs its retry notification cleared. Parked work is
                // likewise never requeued here: only its own account
                // signing in unparks it (see unparkForAccount).
                CompletionState.SYNCED, CompletionState.SUPERSEDED,
                CompletionState.PARKED -> synced(record)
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
