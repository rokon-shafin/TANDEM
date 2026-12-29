package com.tandem.model;

/**
 * Data types the Master Admin can grant one member sight of another member's
 * data for. LOCATION and SCREEN_TIME additionally require the subject's own
 * opt-in consent; the remaining types are permission-matrix entries only
 * (their data endpoints keep their existing visibility rules).
 */
public enum SharingType {
    LOCATION, SCREEN_TIME, TASKS, PLANNER, CALENDAR, FOCUS, HABITS
}
