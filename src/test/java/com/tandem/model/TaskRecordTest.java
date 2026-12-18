package com.tandem.model;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.time.ZoneId;
import static org.junit.jupiter.api.Assertions.*;

class TaskRecordTest {
    @Test void completionRecordsTimestampAndCanBeReopened() {
        TaskRecord task = new TaskRecord();
        task.setStatus(TaskRecord.Status.COMPLETED);
        assertNotNull(task.getCompletedAt());
        task.setStatus(TaskRecord.Status.IN_PROGRESS);
        assertNull(task.getCompletedAt());
    }

    @Test void overdueExcludesCompletedAndCancelledTasks() {
        TaskRecord task = new TaskRecord();
        ZoneId zone = ZoneId.of("UTC");
        task.setDeadline(LocalDate.now(zone).minusDays(1));
        assertTrue(task.isOverdue(zone));
        task.setStatus(TaskRecord.Status.COMPLETED);
        assertFalse(task.isOverdue(zone));
        task.setStatus(TaskRecord.Status.CANCELLED);
        assertFalse(task.isOverdue(zone));
    }
}
