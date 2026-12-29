-- Refresh-token rotation grace window.
--
-- Rotation used to replace the stored refresh-token hash immediately, so a
-- client whose refresh response was lost (timeout, connection drop, app
-- killed) held only the previous token and was logged out on its next
-- attempt, even though it had done nothing wrong.
--
-- When a refresh token is rotated out, its SHA-256 hash is kept here for
-- 60 seconds. Presenting it again inside that window is treated as a retry
-- of the same refresh and issues fresh tokens; the deadline is fixed at
-- rotation time and retries never extend it. Tokens issued during the
-- window are also kept until the same deadline, so two concurrent
-- refreshes of one session cannot invalidate each other's result. Only
-- hashes are stored, never a usable token, and rows are deleted when the
-- session is revoked or the window passes.
CREATE TABLE mobile_session_refresh_grace_tokens (
    id BIGSERIAL PRIMARY KEY,
    mobile_session_id BIGINT NOT NULL REFERENCES mobile_sessions(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    valid_until TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX mobile_session_refresh_grace_session_idx
    ON mobile_session_refresh_grace_tokens(mobile_session_id);
CREATE INDEX mobile_session_refresh_grace_valid_until_idx
    ON mobile_session_refresh_grace_tokens(valid_until);
