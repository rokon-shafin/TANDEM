-- Keep the database constraint aligned with SharingType. V33 originally
-- allowed only the first shared modules; current sharing settings persist
-- grants for every workspace module.
ALTER TABLE sharing_permission
    DROP CONSTRAINT sharing_permission_type_check;

ALTER TABLE sharing_permission
    ADD CONSTRAINT sharing_permission_type_check CHECK (type IN (
        'LOCATION', 'SCREEN_TIME',
        'TASKS', 'GOALS', 'PLANNER', 'CALENDAR', 'ROUTINE', 'JOURNAL',
        'HABITS', 'FOCUS', 'TIME_TRACKING', 'LEARNING', 'KNOWLEDGE',
        'CHALLENGES', 'WEEKLY_PLAN', 'DAILY_REVIEW', 'ACHIEVEMENTS'
    ));
