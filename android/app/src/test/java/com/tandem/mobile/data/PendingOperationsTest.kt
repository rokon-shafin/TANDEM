package com.tandem.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PendingOperationsTest {
    private var counter = 0
    private var now = 1_000L
    private val pending = PendingOperations(newId = { "op-${++counter}" }, nowMillis = { now })

    @Test fun retryOfTheSameActionReusesTheOperationId() {
        val first = pending.begin("42:createTask:Task(title=Report)")
        now += 30_000L
        val retry = pending.begin("42:createTask:Task(title=Report)")
        assertEquals(first.operationId, retry.operationId)
        assertEquals(first.startedAtMillis, retry.startedAtMillis)
    }

    @Test fun aDifferentActionGetsItsOwnOperationId() {
        val task = pending.begin("42:createTask:Task(title=Report)")
        val planner = pending.begin("42:createPlanner:Planner(title=Report)")
        val otherAccount = pending.begin("7:createTask:Task(title=Report)")
        assertNotEquals(task.operationId, planner.operationId)
        assertNotEquals(task.operationId, otherAccount.operationId)
    }

    @Test fun finishingClearsTheEntrySoRepeatingTheActionIsANewOperation() {
        val first = pending.begin("42:createTask:Task(title=Report)")
        pending.finish("42:createTask:Task(title=Report)", first)
        val repeated = pending.begin("42:createTask:Task(title=Report)")
        assertNotEquals(first.operationId, repeated.operationId)
    }

    @Test fun finishingAStaleEntryDoesNotClearANewerAction() {
        val first = pending.begin("42:stopTimer")
        pending.finish("42:stopTimer", first)
        val second = pending.begin("42:stopTimer")
        pending.finish("42:stopTimer", first)
        assertEquals(second.operationId, pending.begin("42:stopTimer").operationId)
    }
    @Test fun pendingActionSurvivesRecreationWithoutStoringRequestContents() {
        var disk = emptyMap<String, PendingOperations.Pending>()
        val first = PendingOperations(newId = { "first" }, nowMillis = { now },
            read = { disk }, write = { disk = it })
        val receipt = first.begin("42:createTask:Private title")
        assertEquals(false, disk.keys.any { it.contains("Private title") })
        val restored = PendingOperations(newId = { "second" }, nowMillis = { now },
            read = { disk }, write = { disk = it })
        assertEquals(receipt, restored.begin("42:createTask:Private title"))
        restored.finish("42:createTask:Private title", receipt)
        assertEquals(emptyMap<String, PendingOperations.Pending>(), disk)
    }

}
