-- Mobile (API v1) device sessions. The refresh token is stored only as a SHA-256 hash.
CREATE TABLE mobile_sessions (
    id BIGSERIAL PRIMARY KEY,
    session_id VARCHAR(64) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    device_name VARCHAR(120) NOT NULL DEFAULT 'Unknown device',
    platform VARCHAR(20) NOT NULL DEFAULT 'Android',
    refresh_token_hash VARCHAR(64) NOT NULL,
    token_secret VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_used_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ
);
CREATE INDEX mobile_sessions_user_idx ON mobile_sessions(user_id);
CREATE UNIQUE INDEX mobile_sessions_refresh_hash_idx ON mobile_sessions(refresh_token_hash);

-- Device push tokens registered by the Android client for notification delivery.
CREATE TABLE mobile_device_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token VARCHAR(400) NOT NULL,
    platform VARCHAR(20) NOT NULL DEFAULT 'Android',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_used_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX mobile_device_tokens_token_idx ON mobile_device_tokens(token);
CREATE INDEX mobile_device_tokens_user_idx ON mobile_device_tokens(user_id);
