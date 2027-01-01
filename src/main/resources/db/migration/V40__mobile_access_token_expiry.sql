-- The advertised access-token TTL is one hour. Existing sessions keep their
-- valid refresh-token expiry and refresh once after this column is deployed.
ALTER TABLE mobile_sessions
    ADD COLUMN access_expires_at TIMESTAMPTZ;

UPDATE mobile_sessions
SET access_expires_at = CURRENT_TIMESTAMP;

ALTER TABLE mobile_sessions
    ALTER COLUMN access_expires_at SET NOT NULL;
