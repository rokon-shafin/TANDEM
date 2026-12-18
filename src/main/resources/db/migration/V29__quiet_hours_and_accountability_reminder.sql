-- Quiet hours and the accountability early reminder, requested by the Android client.
ALTER TABLE users ADD COLUMN quiet_hours_start TIME;
ALTER TABLE users ADD COLUMN quiet_hours_end TIME;
ALTER TABLE users ADD COLUMN accountability_early_reminder_minutes INTEGER NOT NULL DEFAULT 15;
ALTER TABLE users ADD CONSTRAINT users_accountability_early_reminder_check
    CHECK (accountability_early_reminder_minutes IN (0, 5, 10, 15, 30, 60));
