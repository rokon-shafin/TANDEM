package com.tandem.model;

/**
 * Data types the Master Admin can grant one member sight of another member's
 * data for. LOCATION and SCREEN_TIME additionally require the subject's own
 * opt-in consent. The remaining types cover workspace modules so cross-account
 * access can be controlled by explicit grants.
 */
public enum SharingType {
    LOCATION, SCREEN_TIME,
    TASKS, GOALS, PLANNER, CALENDAR, ROUTINE, JOURNAL, HABITS, FOCUS,
    TIME_TRACKING, LEARNING, KNOWLEDGE, CHALLENGES, WEEKLY_PLAN,
    DAILY_REVIEW, ACHIEVEMENTS
}
