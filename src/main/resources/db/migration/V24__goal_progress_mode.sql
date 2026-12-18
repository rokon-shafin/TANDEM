-- Existing goals retain their manually recorded progress.
ALTER TABLE goals ADD COLUMN progress_mode VARCHAR(16) NOT NULL DEFAULT 'MANUAL';
ALTER TABLE goals ADD CONSTRAINT goals_progress_mode_check
    CHECK (progress_mode IN ('MANUAL', 'MILESTONES'));
