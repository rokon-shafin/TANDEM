-- Unify the two visibility systems and remove the module-access trap.
--
-- Before this, the sharing permission matrix (V33) and the older
-- member_data_visibility rules (V12) were disjoint: granting TASKS /
-- PLANNER / CALENDAR / FOCUS / HABITS in the matrix changed nothing on
-- the module endpoints, and a legacy rule was invisible in the matrix, so
-- one account could not see another's data with no explanation. The
-- application now mirrors grants both ways; this migration reconciles
-- the rows that already exist.
--
-- It also backfills the LOCATION / SCREEN_TIME modules into explicit
-- feature lists chosen before those modules existed. Without them a
-- member's own location / screen-time uploads were rejected even after
-- consent, so the account looked permanently invisible. Blank lists are
-- left alone (the admin may have removed every module on purpose); new
-- registrations normalise blank to ALL in the application.

-- 1. Legacy grants become sharing-matrix grants (existing matrix rows win).
INSERT INTO sharing_permission (viewer_id, subject_id, type, allowed, updated_by, updated_at)
SELECT viewer_id, owner_id, module, TRUE, NULL, now()
FROM member_data_visibility
WHERE can_view = TRUE
  AND module IN ('TASKS', 'PLANNER', 'CALENDAR', 'FOCUS', 'HABITS')
ON CONFLICT (viewer_id, subject_id, type) DO NOTHING;

-- 2. Sharing-matrix grants/revokes become legacy rules for member pairs
--    (the matrix is the newer screen, so it wins where both exist).
--    Pairs involving the Master Admin have no legacy row by design.
INSERT INTO member_data_visibility (owner_id, viewer_id, module, can_view, updated_at)
SELECT p.subject_id, p.viewer_id, p.type, p.allowed, now()
FROM sharing_permission p
JOIN users viewer ON viewer.id = p.viewer_id AND viewer.role <> 'MASTER_ADMIN'
JOIN users subject ON subject.id = p.subject_id AND subject.role <> 'MASTER_ADMIN'
WHERE p.type IN ('TASKS', 'PLANNER', 'CALENDAR', 'FOCUS', 'HABITS')
ON CONFLICT (owner_id, viewer_id, module)
DO UPDATE SET can_view = EXCLUDED.can_view, updated_at = now();

-- 3. Sharing modules into explicit feature lists that predate them.
UPDATE users
SET feature_access = feature_access || ',LOCATION'
WHERE feature_access IS NOT NULL
  AND btrim(feature_access) <> ''
  AND upper(btrim(feature_access)) <> 'ALL'
  AND upper(feature_access) NOT LIKE '%LOCATION%';

UPDATE users
SET feature_access = feature_access || ',SCREEN_TIME'
WHERE feature_access IS NOT NULL
  AND btrim(feature_access) <> ''
  AND upper(btrim(feature_access)) <> 'ALL'
  AND upper(feature_access) NOT LIKE '%SCREEN_TIME%';

UPDATE invitations
SET allowed_features = allowed_features || ',LOCATION'
WHERE allowed_features IS NOT NULL
  AND btrim(allowed_features) <> ''
  AND upper(btrim(allowed_features)) <> 'ALL'
  AND upper(allowed_features) NOT LIKE '%LOCATION%';

UPDATE invitations
SET allowed_features = allowed_features || ',SCREEN_TIME'
WHERE allowed_features IS NOT NULL
  AND btrim(allowed_features) <> ''
  AND upper(btrim(allowed_features)) <> 'ALL'
  AND upper(allowed_features) NOT LIKE '%SCREEN_TIME%';
