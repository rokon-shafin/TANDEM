package com.tandem.mobile.notifications

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.util.UUID

enum class CompletionState { PENDING, FAILED, SYNCED }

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

/** The backing store must commit synchronously before any alarm is cancelled. */
class CompletionLedger(
    private val read: () -> String?,
    private val write: (String) -> Unit,
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    private val gson = Gson()
    private val listType = object : TypeToken<List<ReminderCompletion>>() {}.type

    @Synchronized
    fun all(): List<ReminderCompletion> {
        val raw = read() ?: return emptyList()
        return gson.fromJson<List<ReminderCompletion>>(raw, listType) ?: emptyList()
    }

    @Synchronized
    fun begin(target: CompletionTarget): ReminderCompletion {
        val records = all()
        records.firstOrNull { it.target == target }?.let { return it }
        return ReminderCompletion(target, newId()).also { save(records + it) }
    }

    @Synchronized
    fun find(id: String): ReminderCompletion? = all().firstOrNull { it.operationId == id }

    @Synchronized
    fun transition(id: String, state: CompletionState, code: Int? = null): ReminderCompletion? {
        val records = all()
        val old = records.firstOrNull { it.operationId == id } ?: return null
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

    @Synchronized
    fun suppresses(target: CompletionTarget): Boolean =
        all().any { it.target == target && it.state != CompletionState.SYNCED }

    /** Retain a short receipt for duplicate taps, then discard synchronized records. */
    @Synchronized
    fun pruneSynced(now: Long = System.currentTimeMillis()) {
        val records = all()
        val kept = records.filterNot { it.state == CompletionState.SYNCED && now - it.updatedAtMillis > 86_400_000L }
        if (kept.size != records.size) save(kept)
    }

    private fun save(records: List<ReminderCompletion>) = write(gson.toJson(records))
}

object ReminderCompletionStore {
    private const val PREFS = "tandem_reminder_completions_v1"
    private const val KEY = "records"
    @Volatile private var instance: CompletionLedger? = null

    fun ledger(context: Context): CompletionLedger = instance ?: synchronized(this) {
        instance ?: context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let { prefs ->
            CompletionLedger({ prefs.getString(KEY, null) }, { value ->
                check(prefs.edit().putString(KEY, value).commit()) { "Could not save completion." }
            }).also { instance = it }
        }
    }
}

internal enum class CompletionResult { SUCCESS, RETRY, FAILED }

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
        CompletionState.SYNCED -> Unit
    }
}

/** Apply a delivery result to the durable record before reporting it to the worker. */
internal suspend fun completionAttempt(
    ledger: CompletionLedger, id: String, send: suspend () -> Int
): CompletionResult {
    var code: Int? = null
    val result = submitCompletion { send().also { code = it } }
    when (result) {
        CompletionResult.SUCCESS -> ledger.transition(id, CompletionState.SYNCED)
        CompletionResult.FAILED -> ledger.transition(id, CompletionState.FAILED, code)
        CompletionResult.RETRY -> Unit
    }
    return result
}


/** Reconstruct work after startup or boot, including a crash before enqueue. */
internal fun recoverCompletionRecords(
    records: List<ReminderCompletion>,
    pending: (ReminderCompletion) -> Unit,
    failed: (ReminderCompletion) -> Unit,
    synced: (ReminderCompletion) -> Unit
) {
    records.forEach { record ->
        when (record.state) {
            CompletionState.PENDING -> pending(record)
            CompletionState.FAILED -> failed(record)
            CompletionState.SYNCED -> synced(record)
        }
    }
}
