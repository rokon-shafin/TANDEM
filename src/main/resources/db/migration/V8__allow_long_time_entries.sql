-- Preserve existing durations while allowing manually tracked sessions longer than 24 hours.
ALTER TABLE time_entries
    ALTER COLUMN duration_seconds TYPE BIGINT;

ALTER TABLE time_entries
    DROP CONSTRAINT IF EXISTS time_entries_duration_seconds_check;

ALTER TABLE time_entries
    ADD CONSTRAINT time_entries_duration_seconds_check
    CHECK (duration_seconds IS NULL OR duration_seconds >= 0);
