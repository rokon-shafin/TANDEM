-- Preserve sub-minute time across separate timer and focus sessions.
ALTER TABLE tasks ADD COLUMN actual_seconds_remainder INTEGER NOT NULL DEFAULT 0;
ALTER TABLE tasks ADD CONSTRAINT tasks_actual_seconds_remainder_check
    CHECK (actual_seconds_remainder BETWEEN 0 AND 59 AND
           (actual_minutes < 525600 OR actual_seconds_remainder = 0));
