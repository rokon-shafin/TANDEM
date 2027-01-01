-- Reconcile explicit module grants already present in the sharing matrix.
-- The legacy repository queries still use member_data_visibility, so backfill
-- every explicit matrix decision (including revokes and Admin-owned records)
-- into that read policy. CRUD rights remain false by default.
INSERT INTO member_data_visibility (owner_id, viewer_id, module, can_view, can_create, can_edit, can_delete, updated_at)
SELECT p.subject_id, p.viewer_id, p.type, p.allowed, FALSE, FALSE, FALSE, now()
FROM sharing_permission p
WHERE p.type IN (
    'TASKS', 'GOALS', 'PLANNER', 'CALENDAR', 'ROUTINE', 'JOURNAL', 'HABITS',
    'FOCUS', 'TIME_TRACKING', 'LEARNING', 'KNOWLEDGE', 'CHALLENGES',
    'WEEKLY_PLAN', 'DAILY_REVIEW', 'ACHIEVEMENTS'
)
ON CONFLICT (owner_id, viewer_id, module)
DO UPDATE SET can_view = EXCLUDED.can_view, updated_at = now();
