package com.tandem.repository;

public final class TaskPriorityOrder {
    // A function expression prevents Spring Data from prefixing the CASE expression with the query alias.
    public static final String RANK = "coalesce(case t.priority "
            + "when com.tandem.model.TaskRecord.Priority.LOW then 0 "
            + "when com.tandem.model.TaskRecord.Priority.MEDIUM then 1 "
            + "when com.tandem.model.TaskRecord.Priority.HIGH then 2 "
            + "when com.tandem.model.TaskRecord.Priority.CRITICAL then 3 else -1 end, -1)";

    private TaskPriorityOrder() {}
}
