ALTER TABLE focus_sessions
    ADD COLUMN paused_at TIMESTAMPTZ,
    ADD COLUMN paused_seconds INTEGER NOT NULL DEFAULT 0 CHECK (paused_seconds >= 0);
