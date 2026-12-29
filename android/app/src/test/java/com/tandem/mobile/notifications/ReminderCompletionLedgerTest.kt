package com.tandem.mobile.notifications

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReminderCompletionLedgerTest {
    private var disk: String? = null
    private var ids = 0
    private fun reopen() = CompletionLedger({ disk }, { disk = it }, { "operation-${++ids}" })
    private val target = CompletionTarget.create(1, "planner:7", "2026-12-29")!!

    @Test fun donePersistsBeforeCancellingAndEnqueuing() {
        val ledger = reopen()
        val events = mutableListOf<String>()
        queueCompletion(ledger, target, {
            assertNotNull(reopen().find("operation-1"))
            events += "cancel"
        }, { events += "enqueue:$it" }, { fail("Unexpected failure") })
        assertEquals(listOf("cancel", "enqueue:operation-1"), events)
        assertEquals(CompletionState.PENDING, reopen().find("operation-1")!!.state)
    }

    @Test fun duplicateDoneReusesOperationAndCancelsOnlyMatchingPhases() {
        val ledger = reopen()
        val phases = WorkReminderPhase.entries.map {
            StoredWorkReminder("planner:7", "Title", it, 1, 15, NotificationSoundChoice.CHIME, true,
                accountId = 1, occurrenceDate = "2026-12-29")
        }
        val other = phases.first().copy(occurrenceDate = "2026-12-30")
        val queued = mutableSetOf<String>()
        repeat(2) {
            queueCompletion(ledger, target, {
                assertEquals(3, phases.count(it::matches))
                assertFalse(it.matches(other))
            }, { queued += it }, { fail("Unexpected failure") })
        }
        assertEquals(setOf("operation-1"), queued)
        assertEquals(1, ledger.all().size)
    }

    @Test fun recreationRecoversPendingAndRetriesTransientFailures() = runBlocking {
        reopen().begin(target)
        val restored = reopen()
        val id = restored.all().single().operationId
        assertEquals(CompletionResult.RETRY, completionAttempt(restored, id) { throw IOException("offline") })
        assertEquals(CompletionResult.RETRY, completionAttempt(reopen(), id) { 503 })
        assertEquals(CompletionState.PENDING, reopen().find(id)!!.state)
        assertEquals(CompletionResult.SUCCESS, completionAttempt(reopen(), id) { 204 })
        assertEquals(CompletionState.SYNCED, reopen().find(id)!!.state)
    }

    @Test fun bootRecoveryRequeuesCommittedWorkWithoutCreatingAnotherOperation() {
        val id = reopen().begin(target).operationId
        val queued = mutableListOf<String>()
        recoverCompletionRecords(reopen().all(), { queued += it.operationId },
            { fail("Unexpected failure") }, { fail("Unexpected receipt") })
        assertEquals(listOf(id), queued)
        assertEquals(id, reopen().begin(target).operationId)
    }

    @Test fun permanentFailureIsRecoverableWithSameOperation() = runBlocking {
        val ledger = reopen()
        val id = ledger.begin(target).operationId
        assertEquals(CompletionResult.FAILED, completionAttempt(ledger, id) { 422 })
        val failed = reopen().find(id)!!
        assertEquals(CompletionState.FAILED, failed.state)
        assertEquals(422, failed.failureCode)
        assertTrue(reopen().suppresses(target))
        reopen().transition(id, CompletionState.PENDING)
        assertEquals(id, reopen().begin(target).operationId)
    }

    @Test fun responseLossRetriesTheSameOperationAfterRecreation() = runBlocking {
        val id = reopen().begin(target).operationId
        val applied = mutableSetOf<String>()
        assertEquals(CompletionResult.RETRY, completionAttempt(reopen(), id) {
            applied += id
            throw IOException("response lost")
        })
        val restored = reopen().all().single()
        assertEquals(CompletionResult.SUCCESS, completionAttempt(reopen(), restored.operationId) {
            applied += restored.operationId
            200
        })
        assertEquals(setOf(id), applied)
        assertFalse(reopen().suppresses(target))
    }

    @Test fun onlineCompletionMarksTheRecordSynced() = runBlocking {
        val ledger = reopen()
        val id = ledger.begin(target).operationId
        assertEquals(CompletionResult.SUCCESS, completionAttempt(ledger, id) { 204 })
        assertEquals(CompletionState.SYNCED, reopen().find(id)!!.state)
    }

    @Test fun synchronizedReceiptCanBePrunedOrReplacedForNewSchedule() = runBlocking {
        val ledger = reopen()
        val id = ledger.begin(target).operationId
        completionAttempt(ledger, id) { 200 }
        assertEquals(id, ledger.begin(target).operationId)
        ledger.pruneSynced(Long.MAX_VALUE)
        assertTrue(ledger.all().isEmpty())
        val next = ledger.begin(target).operationId
        completionAttempt(ledger, next) { 200 }
        ledger.forgetSynced(target)
        assertTrue(ledger.all().isEmpty())
    }
}
