-- Blank feature_access was the legacy "never backfilled" state and was read
-- as "all modules denied", so existing members silently lost modules
-- (including NOTIFICATIONS, which made reminder polling fail with 403).
-- Blank means all modules; backfill it explicitly. An admin restriction to
-- no optional modules is stored as the NONE sentinel and is untouched here.
UPDATE users
SET feature_access = 'ALL'
WHERE feature_access IS NULL OR btrim(feature_access) = '';

UPDATE invitations
SET allowed_features = 'ALL'
WHERE allowed_features IS NULL OR btrim(allowed_features) = '';
