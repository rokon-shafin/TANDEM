-- Snooze support for the API v1 notification endpoints.
ALTER TABLE notifications ADD COLUMN snoozed_until TIMESTAMPTZ;
