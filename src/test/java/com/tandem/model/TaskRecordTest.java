package com.tandem.model;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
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
        task.setDeadline(LocalDate.now().minusDays(1));
        assertTrue(task.isOverdue());
        task.setStatus(TaskRecord.Status.COMPLETED);
        assertFalse(task.isOverdue());
        task.setStatus(TaskRecord.Status.CANCELLED);
        assertFalse(task.isOverdue());
    }
}
