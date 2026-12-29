-- Staged Android auto-update gate.
--
-- CI publishes every main build to the GitHub "latest-debug" release, but
-- publishing alone offers the build to nobody. This singleton row is the
-- server-side gate: it remembers the one version the Master Admin has
-- approved for all members (a full metadata snapshot, so members keep
-- downloading exactly the approved APK even after a newer, still
-- unapproved build is published) and the version the admin held/rejected.
--
-- Member update checks read only the approved snapshot. A pending or held
-- build is never exposed to a member account by any endpoint; only the
-- Master Admin endpoints may see the latest published metadata.
CREATE TABLE app_update_state (
    id BIGINT PRIMARY KEY CHECK (id = 1),
    approved_version_code BIGINT,
    approved_version_name VARCHAR(32),
    approved_apk_url TEXT,
    approved_sha256 VARCHAR(64),
    approved_notes TEXT,
    approved_size_bytes BIGINT,
    approved_at TIMESTAMPTZ,
    approved_by_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    held_version_code BIGINT,
    held_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
INSERT INTO app_update_state (id) VALUES (1);
