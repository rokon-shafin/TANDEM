ALTER TABLE users ADD COLUMN task_reminder_minutes INTEGER NOT NULL DEFAULT 0;
ALTER TABLE users ADD CONSTRAINT users_task_reminder_minutes_check CHECK (task_reminder_minutes IN (0, 30, 60, 120, 240, 480));

CREATE TABLE class_routines (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    weekday VARCHAR(12) NOT NULL CHECK (weekday IN ('MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY')),
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    subject VARCHAR(120) NOT NULL,
    room VARCHAR(80),
    instructor VARCHAR(120),
    color VARCHAR(20) NOT NULL DEFAULT 'BLUE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT class_routines_time_order CHECK (end_time > start_time)
);
CREATE INDEX class_routines_owner_day_start_idx ON class_routines(owner_id, weekday, start_time);
