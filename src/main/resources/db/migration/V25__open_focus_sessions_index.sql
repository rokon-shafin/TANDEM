-- Recovery only scans unfinished sessions.
CREATE INDEX focus_sessions_open_started_idx ON focus_sessions(started_at, id)
    WHERE completed_at IS NULL;
