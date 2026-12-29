-- Idempotency records for API v1 writes (X-Service-Operation-ID).
--
-- The Android client sends one operation id per user action and reuses it
-- when that action is retried (timeout, lost response, double tap, or the
-- 401-refresh resend). Before this table the header was accepted by the
-- controllers and then ignored, so a retried create inserted a second row.
--
-- One row per (user, operation id): the unique constraint is what makes
-- concurrent repeats safe. The first request claims the row as IN_PROGRESS,
-- executes, then stores its 2xx response as COMPLETED; a repeat with the
-- same request fingerprint replays that stored response instead of
-- executing the write again. The fingerprint is a SHA-256 of
-- method + path + query + body, so reusing an operation id for a different
-- request is detected and rejected rather than silently replayed.
--
-- expires_at is a short lease while IN_PROGRESS (a crashed request must not
-- block the operation forever) and a longer retention once COMPLETED.
-- Credential-issuing and one-time-secret endpoints (auth, invitation
-- creation, password reset/change, device tokens, attachment upload and
-- location/screen-time telemetry) never write rows here, so no token,
-- password or invitation code is ever stored in response_body.
CREATE TABLE api_idempotency_records (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    operation_id VARCHAR(128) NOT NULL,
    claim_token VARCHAR(36) NOT NULL,
    request_method VARCHAR(10) NOT NULL,
    request_path VARCHAR(512) NOT NULL,
    request_fingerprint VARCHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    http_status INTEGER,
    content_type VARCHAR(255),
    response_body TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT api_idempotency_records_user_operation_key UNIQUE (user_id, operation_id)
);
CREATE INDEX api_idempotency_records_expires_idx ON api_idempotency_records(expires_at);
