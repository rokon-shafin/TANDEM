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

    // --- Explicit reschedule/reopen supersedes old completion (issue 4) ---

    @Test fun explicitRescheduleSupersedesPendingFailedAndSynced() = runBlocking {
        for (state in listOf(CompletionState.PENDING, CompletionState.FAILED, CompletionState.SYNCED)) {
            disk = null; ids = 0
            val ledger = reopen()
            val id = ledger.begin(target).operationId
            when (state) {
                CompletionState.PENDING -> Unit
                CompletionState.FAILED -> completionAttempt(ledger, id) { 422 }
                CompletionState.SYNCED -> completionAttempt(ledger, id) { 200 }
                CompletionState.SUPERSEDED, CompletionState.PARKED -> fail("unreachable")
            }
            assertEquals(state, reopen().find(id)!!.state)
            val cancelledWork = mutableListOf<String>()
            val changed = supersedeCompletionForItem(reopen(), 1, "planner:7") { cancelledWork += it }
            assertEquals(listOf(id), changed.map { it.operationId })
            assertEquals(listOf(id), cancelledWork)
            assertEquals(CompletionState.SUPERSEDED, reopen().find(id)!!.state)
            // The rescheduled item's new alert is not suppressed, in any state.
            assertFalse(reopen().suppresses(target))
            // A later Done is a new cycle with a fresh operation, then reuses it.
            val next = reopen().begin(target)
            assertNotEquals(id, next.operationId)
            assertEquals(CompletionState.PENDING, next.state)
            assertEquals(next.operationId, reopen().begin(target).operationId)
            assertTrue(reopen().suppresses(target))
        }
    }

    @Test fun rescheduleToNewDateSupersedesCompletionRecordedUnderOldDate() {
        val ledger = reopen()
        val oldId = ledger.begin(target).operationId
        val newTarget = CompletionTarget.create(1, "planner:7", "2027-01-05")!!
        // Moving the date changes the occurrence identity; whole-item
        // supersede still catches the old record and frees the new alert.
        supersedeCompletionForItem(ledger, 1, "planner:7") { }
        assertEquals(CompletionState.SUPERSEDED, reopen().find(oldId)!!.state)
        assertFalse(reopen().suppresses(newTarget))
        assertFalse(reopen().suppresses(target))
        // Other accounts/items are untouched.
        val other = CompletionTarget.create(2, "planner:7", "2026-12-29")!!
        val otherId = ledger.begin(other).operationId
        supersedeCompletionForItem(ledger, 1, "planner:7") { }
        assertEquals(CompletionState.PENDING, reopen().find(otherId)!!.state)
    }

    @Test fun plannerReopenSupersedesOnlyThatOccurrence() {
        val ledger = reopen()
        val reopenedId = ledger.begin(target).operationId
        val otherDate = CompletionTarget.create(1, "planner:7", "2026-12-30")!!
        val otherId = ledger.begin(otherDate).operationId
        val cancelledWork = mutableListOf<String>()
        supersedeCompletionForOccurrence(ledger, target) { cancelledWork += it }
        assertEquals(listOf(reopenedId), cancelledWork)
        assertEquals(CompletionState.SUPERSEDED, reopen().find(reopenedId)!!.state)
        assertEquals(CompletionState.PENDING, reopen().find(otherId)!!.state)
        assertTrue(reopen().suppresses(otherDate))
    }

    @Test fun supersededWorkerRechecksAndNeverSubmits() = runBlocking {
        val ledger = reopen()
        val id = ledger.begin(target).operationId
        supersedeCompletionForItem(ledger, 1, "planner:7") { }
        var sends = 0
        assertEquals(CompletionResult.SUPERSEDED, completionAttempt(reopen(), id) { sends++; 200 })
        assertEquals(0, sends)
        assertEquals(CompletionState.SUPERSEDED, reopen().find(id)!!.state)
        // A late transition from the old worker cannot resurrect it.
        assertEquals(CompletionState.SUPERSEDED, reopen().transition(id, CompletionState.SYNCED)!!.state)
        assertEquals(CompletionState.SUPERSEDED, reopen().find(id)!!.state)
    }

    @Test fun supersedeDuringSubmitReportsSupersededNotSuccess() = runBlocking {
        val ledger = reopen()
        val id = ledger.begin(target).operationId
        // User reschedules while the old worker's submission is in flight:
        // the worker must not treat it as success (which cancels the new
        // alert) or failure (which offers a retry of the old operation).
        val result = completionAttempt(ledger, id) {
            supersedeCompletionForItem(reopen(), 1, "planner:7") { }
            200
        }
        assertEquals(CompletionResult.SUPERSEDED, result)
        assertEquals(CompletionState.SUPERSEDED, reopen().find(id)!!.state)
        assertFalse(reopen().suppresses(target))
    }

    @Test fun normalDoneRetryAndIdempotencyPreservedWithoutReschedule() = runBlocking {
        val ledger = reopen()
        val id = ledger.begin(target).operationId
        assertEquals(id, reopen().begin(target).operationId)
        assertEquals(CompletionResult.RETRY, completionAttempt(reopen(), id) { 503 })
        assertEquals(CompletionState.PENDING, reopen().find(id)!!.state)
        assertTrue(reopen().suppresses(target))
        assertEquals(CompletionResult.FAILED, completionAttempt(reopen(), id) { 422 })
        assertEquals(id, reopen().begin(target).operationId)
        reopen().transition(id, CompletionState.PENDING)
        assertEquals(CompletionResult.SUCCESS, completionAttempt(reopen(), id) { 200 })
        assertEquals(id, reopen().begin(target).operationId)
    }

    @Test fun supersededRecordsAreNotRecoveredAsWorkAndArePruned() {
        val ledger = reopen()
        val id = ledger.begin(target).operationId
        supersedeCompletionForItem(ledger, 1, "planner:7") { }
        val cleared = mutableListOf<String>()
        recoverCompletionRecords(reopen().all(),
            { fail("superseded must not requeue") },
            { fail("superseded must not offer retry") },
            { cleared += it.operationId })
        assertEquals(listOf(id), cleared)
        reopen().pruneSynced(Long.MAX_VALUE)
        assertTrue(reopen().all().isEmpty())
    }

    // --- Logout / expiry / account switch parks completion work (issue 5) ---

    @Test fun sessionEndCancelsWorkAndParksPendingAndFailed() = runBlocking {
        val ledger = reopen()
        val pendingId = ledger.begin(target).operationId
        val failedTarget = CompletionTarget.create(1, "task:9", null)!!
        val failedId = ledger.begin(failedTarget).operationId
        completionAttempt(ledger, failedId) { 422 }
        val syncedTarget = CompletionTarget.create(1, "task:10", null)!!
        val syncedId = ledger.begin(syncedTarget).operationId
        completionAttempt(ledger, syncedId) { 200 }
        val recordedAt = reopen().find(pendingId)!!.updatedAtMillis

        val cancelledWork = mutableListOf<String>()
        val parked = parkCompletions(reopen(), null, { cancelledWork += it })
        assertEquals(setOf(pendingId, failedId), parked.map { it.operationId }.toSet())
        assertEquals(setOf(pendingId, failedId), cancelledWork.toSet())
        assertEquals(CompletionState.PARKED, reopen().find(pendingId)!!.state)
        val parkedFailed = reopen().find(failedId)!!
        assertEquals(CompletionState.PARKED, parkedFailed.state)
        assertEquals(422, parkedFailed.failureCode)
        // Parking preserves the recorded time: it cannot extend retention.
        assertEquals(recordedAt, reopen().find(pendingId)!!.updatedAtMillis)
        assertEquals(CompletionState.SYNCED, reopen().find(syncedId)!!.state)
        // A parked completion still suppresses its own account's alert and
        // a stray worker run never submits it.
        assertTrue(reopen().suppresses(target))
        var sends = 0
        assertEquals(CompletionResult.PARKED, completionAttempt(reopen(), pendingId) { sends++; 200 })
        assertEquals(0, sends)
        // A late worker transition cannot unfreeze a parked record.
        assertEquals(CompletionState.PARKED, reopen().transition(pendingId, CompletionState.SYNCED)!!.state)
    }

    @Test fun unsentRecordsExpireAfterSevenDaysAndReceiptsAfterOne() {
        val now = 1_800_000_000_000L
        val day = 86_400_000L
        val records = listOf(
            ReminderCompletion(target, "op-pending-old", CompletionState.PENDING, null, now - 7 * day - 1),
            ReminderCompletion(CompletionTarget.create(1, "task:9", null)!!, "op-failed-old", CompletionState.FAILED, 422, now - 7 * day - 1),
            ReminderCompletion(CompletionTarget.create(1, "task:10", null)!!, "op-parked-old", CompletionState.PARKED, null, now - 7 * day - 1),
            ReminderCompletion(CompletionTarget.create(1, "task:11", null)!!, "op-parked-fresh", CompletionState.PARKED, 500, now - 7 * day + 1_000),
            ReminderCompletion(CompletionTarget.create(1, "task:12", null)!!, "op-pending-fresh", CompletionState.PENDING, null, now - day),
            ReminderCompletion(CompletionTarget.create(1, "task:13", null)!!, "op-synced-old", CompletionState.SYNCED, null, now - day - 1),
            ReminderCompletion(CompletionTarget.create(1, "task:14", null)!!, "op-superseded-old", CompletionState.SUPERSEDED, null, now - day - 1)
        )
        val (ledger, _) = ledgerOver(com.google.gson.Gson().toJson(records))
        val cancelledWork = mutableListOf<String>()
        // Session-end parking also prunes expired records and cancels work.
        parkCompletions(ledger, null, { cancelledWork += it }, now)
        assertEquals(
            setOf("op-pending-old", "op-failed-old", "op-parked-old", "op-synced-old", "op-superseded-old"),
            cancelledWork.toSet() - setOf("op-parked-fresh", "op-pending-fresh")
        )
        assertEquals(setOf("op-parked-fresh", "op-pending-fresh"), ledger.all().map { it.operationId }.toSet())
        assertTrue(ledger.all().all { it.state == CompletionState.PARKED })
    }

    @Test fun differentAccountCannotUnparkResurrectOrSubmit() = runBlocking {
        val ledger = reopen()
        val id = ledger.begin(target).operationId
        parkCompletions(reopen(), null, cancelWork = { })
        // Account 2 signs in: recovery parks/cancels account 1's work again
        // and unparks only account 2's records.
        val cancelledWork = mutableListOf<String>()
        parkCompletions(reopen(), 2, { cancelledWork += it })
        assertEquals(listOf(id), cancelledWork)
        assertTrue(reopen().unparkForAccount(2).isEmpty())
        assertEquals(CompletionState.PARKED, reopen().find(id)!!.state)
        val queued = mutableListOf<String>()
        recoverCompletionRecords(reopen().unparkForAccount(2),
            { queued += it.operationId }, { queued += it.operationId }, { })
        assertTrue(queued.isEmpty())
        var sends = 0
        assertEquals(
            CompletionResult.PARKED,
            completionAttempt(reopen(), id, accountStillCurrent = { false }) { sends++; 200 }
        )
        assertEquals(0, sends)
        assertEquals(CompletionState.PARKED, reopen().find(id)!!.state)
    }

    @Test fun sameAccountReloginRecoversParkedCompletionWithSameOperation() = runBlocking {
        val ledger = reopen()
        val pendingId = ledger.begin(target).operationId
        val failedTarget = CompletionTarget.create(1, "task:9", null)!!
        val failedId = ledger.begin(failedTarget).operationId
        completionAttempt(ledger, failedId) { 422 }
        parkCompletions(reopen(), null, cancelWork = { })

        // Same account signs in again within retention: pending requeues,
        // the parked failure returns as FAILED (retry offered), same IDs.
        val recovered = reopen().unparkForAccount(1)
        val queued = mutableListOf<String>()
        val retryOffered = mutableListOf<String>()
        recoverCompletionRecords(recovered,
            { queued += it.operationId }, { retryOffered += it.operationId },
            { fail("no receipt expected") })
        assertEquals(listOf(pendingId), queued)
        assertEquals(listOf(failedId), retryOffered)
        assertEquals(CompletionResult.SUCCESS, completionAttempt(reopen(), pendingId) { 200 })
        assertEquals(CompletionState.SYNCED, reopen().find(pendingId)!!.state)
        assertEquals(pendingId, reopen().begin(target).operationId)
    }

    @Test fun credentialChangeBeforeSubmitParksWithoutSending() = runBlocking {
        val ledger = reopen()
        val id = ledger.begin(target).operationId
        var sends = 0
        // Account switched after the worker started but before it submits.
        val result = completionAttempt(reopen(), id, accountStillCurrent = { false }) { sends++; 200 }
        assertEquals(CompletionResult.PARKED, result)
        assertEquals(0, sends)
        assertEquals(CompletionState.PARKED, reopen().find(id)!!.state)
    }

    @Test fun credentialChangeDuringSubmitParksInsteadOfMarkingSynced() = runBlocking {
        val ledger = reopen()
        val id = ledger.begin(target).operationId
        var accountCurrent = true
        val result = completionAttempt(reopen(), id, accountStillCurrent = { accountCurrent }) {
            // Logout / account switch lands while the call is in flight.
            accountCurrent = false
            200
        }
        assertEquals(CompletionResult.PARKED, result)
        assertEquals(CompletionState.PARKED, reopen().find(id)!!.state)
        // Same account returns: resubmission reuses the operation ID, so a
        // completion that did land server-side dedupes instead of doubling.
        reopen().unparkForAccount(1)
        assertEquals(CompletionResult.SUCCESS, completionAttempt(reopen(), id) { 200 })
        assertEquals(id, reopen().find(id)!!.operationId)
        assertEquals(CompletionState.SYNCED, reopen().find(id)!!.state)
    }

    @Test fun doneTappedAgainAfterParkUnparksSameOperation() {
        val ledger = reopen()
        val id = ledger.begin(target).operationId
        parkCompletions(reopen(), null, cancelWork = { })
        val queued = mutableListOf<String>()
        queueCompletion(reopen(), target, { }, { queued += it }, { fail("Unexpected failure") })
        assertEquals(listOf(id), queued)
        assertEquals(CompletionState.PENDING, reopen().find(id)!!.state)
    }

    // --- Corrupt / incompatible payload recovery (issue 3) ---

    private fun ledgerOver(initial: String?, quarantined: MutableList<String> = mutableListOf()): Pair<CompletionLedger, () -> String?> {
        var stored = initial
        val ledger = CompletionLedger({ stored }, { stored = it }, { "operation-${++ids}" }, { quarantined += it })
        return ledger to { stored }
    }

    @Test fun corruptJsonIsQuarantinedResetAndNeverThrows() {
        val quarantined = mutableListOf<String>()
        val (ledger, stored) = ledgerOver("{not json", quarantined)
        assertTrue(ledger.all().isEmpty())
        assertEquals(listOf("{not json"), quarantined)
        assertEquals("[]", stored())
        // The ledger is usable again immediately (Done/settings/alarm paths).
        val record = ledger.begin(target)
        assertEquals(record, ledger.find(record.operationId))
        assertTrue(ledger.suppresses(target))
    }

    @Test fun wrongTypesAndIncompatibleSchemasResetToEmpty() {
        val badPayloads = listOf(
            "\"just a string\"",
            "{\"records\":[]}",
            "[42]",
            // account as string (Gson would coerce), key as number, state unknown
            "[{\"target\":{\"account\":\"1\",\"key\":\"planner:7\",\"date\":\"2026-12-29\"},\"operationId\":\"op\",\"state\":\"PENDING\",\"updatedAtMillis\":1}]",
            "[{\"target\":{\"account\":1,\"key\":7,\"date\":\"2026-12-29\"},\"operationId\":\"op\",\"state\":\"PENDING\",\"updatedAtMillis\":1}]",
            "[{\"target\":{\"account\":1,\"key\":\"planner:7\",\"date\":\"2026-12-29\"},\"operationId\":\"op\",\"state\":\"DONE\",\"updatedAtMillis\":1}]",
            // fractional / negative / missing fields
            "[{\"target\":{\"account\":1.5,\"key\":\"planner:7\",\"date\":\"2026-12-29\"},\"operationId\":\"op\",\"state\":\"PENDING\",\"updatedAtMillis\":1}]",
            "[{\"target\":{\"account\":0,\"key\":\"planner:7\",\"date\":\"2026-12-29\"},\"operationId\":\"op\",\"state\":\"PENDING\",\"updatedAtMillis\":-1}]",
            "[{\"target\":{\"account\":1,\"key\":\"planner:7\",\"date\":\"2026-12-29\"},\"operationId\":\"op\",\"updatedAtMillis\":1}]",
            // unknown field = incompatible schema
            "[{\"target\":{\"account\":1,\"key\":\"planner:7\",\"date\":\"2026-12-29\"},\"operationId\":\"op\",\"state\":\"PENDING\",\"updatedAtMillis\":1,\"extra\":true}]",
            // planner without a date, blank operation id, duplicate operation
            "[{\"target\":{\"account\":1,\"key\":\"planner:7\"},\"operationId\":\"op\",\"state\":\"PENDING\",\"updatedAtMillis\":1}]",
            "[{\"target\":{\"account\":1,\"key\":\"task:7\"},\"operationId\":\" \",\"state\":\"PENDING\",\"updatedAtMillis\":1}]"
        )
        badPayloads.forEach { payload ->
            val quarantined = mutableListOf<String>()
            val (ledger, stored) = ledgerOver(payload, quarantined)
            assertTrue("payload should reset: $payload", ledger.all().isEmpty())
            assertEquals(listOf(payload), quarantined)
            assertEquals("[]", stored())
            assertFalse(ledger.suppresses(target))
            ledger.pruneSynced()
            ledger.forgetSynced(target)
            assertNull(ledger.find("op"))
        }
    }

    @Test fun nullNestedFieldsResetToEmpty() {
        val badPayloads = listOf(
            "[null]",
            "[{\"target\":null,\"operationId\":\"op\",\"state\":\"PENDING\",\"updatedAtMillis\":1}]",
            "[{\"target\":{\"account\":null,\"key\":\"planner:7\",\"date\":\"2026-12-29\"},\"operationId\":\"op\",\"state\":\"PENDING\",\"updatedAtMillis\":1}]",
            "[{\"target\":{\"account\":1,\"key\":null,\"date\":\"2026-12-29\"},\"operationId\":\"op\",\"state\":\"PENDING\",\"updatedAtMillis\":1}]",
            "[{\"target\":{\"account\":1,\"key\":\"planner:7\",\"date\":\"2026-12-29\"},\"operationId\":null,\"state\":\"PENDING\",\"updatedAtMillis\":1}]",
            "[{\"target\":{\"account\":1,\"key\":\"planner:7\",\"date\":\"2026-12-29\"},\"operationId\":\"op\",\"state\":null,\"updatedAtMillis\":1}]",
            "[{\"target\":{\"account\":1,\"key\":\"planner:7\",\"date\":null},\"operationId\":\"op\",\"state\":\"PENDING\",\"updatedAtMillis\":1}]"
        )
        badPayloads.forEach { payload ->
            val (ledger, stored) = ledgerOver(payload)
            assertTrue("payload should reset: $payload", ledger.all().isEmpty())
            assertEquals("[]", stored())
        }
    }

    @Test fun validRecordsRoundTripExactly() {
        val taskTarget = CompletionTarget.create(2, "task:9", null)!!
        val records = listOf(
            ReminderCompletion(target, "op-1", CompletionState.PENDING, null, 1_700_000_000_000L),
            ReminderCompletion(taskTarget, "op-2", CompletionState.FAILED, 422, 1_700_000_100_000L),
            ReminderCompletion(CompletionTarget.create(3, "planner:8", "2026-12-30")!!, "op-3", CompletionState.SYNCED, null, 0L),
            ReminderCompletion(CompletionTarget.create(3, "task:10", "2026-12-30")!!, "op-4", CompletionState.SUPERSEDED, null, 5L),
            ReminderCompletion(CompletionTarget.create(3, "task:11", null)!!, "op-5", CompletionState.PARKED, 422, 6L)
        )
        val (writer, stored) = ledgerOver(null)
        records.forEach { writer.begin(it.target) }
        // Rewrite with the exact records (begin stamps its own ids/times).
        val (ledger, _) = ledgerOver(com.google.gson.Gson().toJson(records))
        assertEquals(records, ledger.all())
        assertEquals(records[1], ledger.find("op-2"))
        assertTrue(ledger.suppresses(target))
        assertFalse(ledger.suppresses(records[2].target))
        assertNotNull(stored())
    }

    @Test fun quarantineIsBoundedAndReadFailureResets() {
        val quarantined = mutableListOf<String>()
        val huge = "[" + "x".repeat(50_000)
        val (ledger, stored) = ledgerOver(huge, quarantined)
        assertTrue(ledger.all().isEmpty())
        assertEquals(1, quarantined.size)
        assertTrue(quarantined.single().length <= 8_192)
        assertEquals("[]", stored())

        var resetTo: String? = null
        val throwingRead = CompletionLedger(
            { throw ClassCastException("stored type changed") },
            { resetTo = it },
            { "operation-x" },
            { quarantined += it }
        )
        assertTrue(throwingRead.all().isEmpty())
        assertEquals("[]", resetTo)
    }

    @Test fun recoveryStepsAreIsolatedFromEachOther() {
        val ran = mutableListOf<String>()
        val failures = mutableListOf<String>()
        runIsolatedRecoverySteps(
            listOf(
                "completion_recovery" to { throw IllegalStateException("corrupt ledger") },
                "work_alarm_restore" to { ran += "alarms" },
                "sharing_resume" to { ran += "sharing" }
            )
        ) { step, _ -> failures += step }
        assertEquals(listOf("alarms", "sharing"), ran)
        assertEquals(listOf("completion_recovery"), failures)
    }

    @Test fun oneRecordRecoveryFailureDoesNotBlockOthers() {
        val records = listOf(
            ReminderCompletion(target, "op-bad", CompletionState.PENDING, null, 1L),
            ReminderCompletion(CompletionTarget.create(1, "task:5", null)!!, "op-good", CompletionState.PENDING, null, 2L)
        )
        val queued = mutableListOf<String>()
        recoverCompletionRecords(records, { record ->
            if (record.operationId == "op-bad") throw IllegalStateException("enqueue failed")
            queued += record.operationId
        }, { fail("Unexpected failure") }, { fail("Unexpected receipt") })
        assertEquals(listOf("op-good"), queued)
    }
}
