ALTER TABLE users
    ADD COLUMN appearance_theme VARCHAR(20) NOT NULL DEFAULT 'LIGHT' CHECK (appearance_theme IN ('LIGHT','DARK','GRADIENT','SYSTEM')),
    ADD COLUMN accent_palette VARCHAR(20) NOT NULL DEFAULT 'OCEAN' CHECK (accent_palette IN ('OCEAN','LAVENDER','FOREST','SUNSET')),
    ADD COLUMN background_style VARCHAR(20) NOT NULL DEFAULT 'CLOUD' CHECK (background_style IN ('CLOUD','DUSK','PAPER')),
    ADD COLUMN compact_density BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN reduce_motion BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Dhaka';

ALTER TABLE tasks ADD COLUMN estimated_minutes INTEGER CHECK (estimated_minutes IS NULL OR estimated_minutes BETWEEN 1 AND 14400);
ALTER TABLE tasks ADD COLUMN actual_minutes INTEGER NOT NULL DEFAULT 0 CHECK (actual_minutes BETWEEN 0 AND 525600);
ALTER TABLE focus_sessions ADD COLUMN task_id BIGINT REFERENCES tasks(id) ON DELETE SET NULL;
ALTER TABLE focus_sessions ADD COLUMN session_notes VARCHAR(500);
ALTER TABLE focus_sessions ADD COLUMN interruption_count INTEGER NOT NULL DEFAULT 0 CHECK(interruption_count BETWEEN 0 AND 1000);
CREATE INDEX focus_sessions_task_idx ON focus_sessions(task_id) WHERE task_id IS NOT NULL;

CREATE TABLE scheduled_activities (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id),
    title VARCHAR(160) NOT NULL,
    description VARCHAR(2000),
    activity_date DATE NOT NULL,
    start_time TIME,
    end_time TIME,
    all_day BOOLEAN NOT NULL DEFAULT FALSE,
    category VARCHAR(60) NOT NULL DEFAULT 'Personal',
    priority VARCHAR(16) NOT NULL DEFAULT 'MEDIUM' CHECK(priority IN ('LOW','MEDIUM','HIGH','CRITICAL')),
    notes TEXT,
    task_id BIGINT REFERENCES tasks(id) ON DELETE SET NULL,
    goal_id BIGINT REFERENCES goals(id) ON DELETE SET NULL,
    recurrence_type VARCHAR(20) NOT NULL DEFAULT 'NONE' CHECK(recurrence_type IN ('NONE','DAILY','WEEKDAYS','WEEKENDS','WEEKLY','CUSTOM')),
    recurrence_days VARCHAR(32),
    recurrence_until DATE,
    reminder_minutes INTEGER NOT NULL DEFAULT -1 CHECK(reminder_minutes IN (-1,0,5,10,15,30)),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','IN_PROGRESS','COMPLETED','SKIPPED')),
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT scheduled_activity_time_pair CHECK ((all_day = TRUE AND start_time IS NULL AND end_time IS NULL) OR (all_day = FALSE AND start_time IS NOT NULL AND end_time > start_time))
);
CREATE INDEX scheduled_activities_owner_date_idx ON scheduled_activities(owner_id,activity_date,start_time);
CREATE INDEX scheduled_activities_task_idx ON scheduled_activities(task_id) WHERE task_id IS NOT NULL;
CREATE TABLE scheduled_activity_occurrences (
    id BIGSERIAL PRIMARY KEY,
    scheduled_activity_id BIGINT NOT NULL REFERENCES scheduled_activities(id) ON DELETE CASCADE,
    occurrence_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL CHECK(status IN ('PENDING','IN_PROGRESS','COMPLETED','SKIPPED')),
    completed_at TIMESTAMPTZ,
    UNIQUE(scheduled_activity_id,occurrence_date)
);

CREATE TABLE quick_capture_items (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id),
    item_type VARCHAR(20) NOT NULL CHECK(item_type IN ('TASK','IDEA','REMINDER','NOTE','LEARNING','PROJECT')),
    title VARCHAR(200) NOT NULL,
    details TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    converted_type VARCHAR(30),
    converted_id BIGINT,
    converted_at TIMESTAMPTZ
);
CREATE INDEX quick_capture_owner_created_idx ON quick_capture_items(owner_id,created_at DESC);

CREATE TABLE habits (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id),
    name VARCHAR(120) NOT NULL,
    description VARCHAR(1000),
    category VARCHAR(60) NOT NULL DEFAULT 'Personal',
    frequency VARCHAR(20) NOT NULL DEFAULT 'DAILY' CHECK(frequency IN ('DAILY','WEEKLY','SELECTED_DAYS')),
    selected_days VARCHAR(32),
    weekly_target INTEGER NOT NULL DEFAULT 7 CHECK(weekly_target BETWEEN 1 AND 7),
    start_date DATE NOT NULL DEFAULT CURRENT_DATE,
    reminder_time TIME,
    paused BOOLEAN NOT NULL DEFAULT FALSE,
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX habits_owner_active_idx ON habits(owner_id,archived,paused);
CREATE TABLE habit_entries (
    id BIGSERIAL PRIMARY KEY,
    habit_id BIGINT NOT NULL REFERENCES habits(id) ON DELETE CASCADE,
    entry_date DATE NOT NULL,
    completed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed BOOLEAN NOT NULL DEFAULT TRUE,
    note VARCHAR(500),
    UNIQUE(habit_id,entry_date)
);
CREATE INDEX habit_entries_habit_date_idx ON habit_entries(habit_id,entry_date DESC);

CREATE TABLE weekly_plans (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id),
    week_start DATE NOT NULL,
    priorities TEXT,
    reflection TEXT,
    next_week_notes TEXT,
    target_tasks INTEGER NOT NULL DEFAULT 0 CHECK(target_tasks BETWEEN 0 AND 500),
    planned_focus_minutes INTEGER NOT NULL DEFAULT 0 CHECK(planned_focus_minutes BETWEEN 0 AND 10080),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(owner_id,week_start)
);
CREATE TABLE weekly_plan_tasks (
    id BIGSERIAL PRIMARY KEY,
    weekly_plan_id BIGINT NOT NULL REFERENCES weekly_plans(id) ON DELETE CASCADE,
    task_id BIGINT NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
    planned_day DATE NOT NULL,
    UNIQUE(weekly_plan_id,task_id)
);

CREATE TABLE learning_paths (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id),
    title VARCHAR(160) NOT NULL,
    description VARCHAR(2000),
    category VARCHAR(60) NOT NULL DEFAULT 'Learning',
    start_date DATE NOT NULL DEFAULT CURRENT_DATE,
    target_date DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED' CHECK(status IN ('NOT_STARTED','IN_PROGRESS','COMPLETED','PAUSED')),
    associated_goal_id BIGINT REFERENCES goals(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX learning_paths_owner_status_idx ON learning_paths(owner_id,status);
CREATE TABLE learning_topics (
    id BIGSERIAL PRIMARY KEY,
    learning_path_id BIGINT NOT NULL REFERENCES learning_paths(id) ON DELETE CASCADE,
    title VARCHAR(160) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED' CHECK(status IN ('NOT_STARTED','IN_PROGRESS','PRACTICED','COMPLETED')),
    practiced_minutes INTEGER NOT NULL DEFAULT 0 CHECK(practiced_minutes >= 0),
    notes TEXT,
    sort_order INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX learning_topics_path_order_idx ON learning_topics(learning_path_id,sort_order);
CREATE TABLE knowledge_items (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id),
    title VARCHAR(200) NOT NULL,
    content TEXT,
    item_type VARCHAR(20) NOT NULL DEFAULT 'NOTE' CHECK(item_type IN ('NOTE','CODE','LINK','BOOK_NOTE','REFERENCE')),
    category VARCHAR(60) NOT NULL DEFAULT 'General',
    tags VARCHAR(500),
    url VARCHAR(1000),
    learning_path_id BIGINT REFERENCES learning_paths(id) ON DELETE SET NULL,
    task_id BIGINT REFERENCES tasks(id) ON DELETE SET NULL,
    goal_id BIGINT REFERENCES goals(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX knowledge_items_owner_created_idx ON knowledge_items(owner_id,created_at DESC);

CREATE TABLE time_entries (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id),
    task_id BIGINT REFERENCES tasks(id) ON DELETE SET NULL,
    activity_id BIGINT REFERENCES scheduled_activities(id) ON DELETE SET NULL,
    started_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    stopped_at TIMESTAMPTZ,
    duration_seconds INTEGER CHECK(duration_seconds IS NULL OR duration_seconds BETWEEN 0 AND 86400),
    notes VARCHAR(500)
);
CREATE UNIQUE INDEX time_entries_one_active_per_user_idx ON time_entries(owner_id) WHERE stopped_at IS NULL;
CREATE INDEX time_entries_owner_started_idx ON time_entries(owner_id,started_at DESC);

CREATE TABLE daily_reviews (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id),
    review_date DATE NOT NULL,
    achievement VARCHAR(1000),
    difficulty VARCHAR(1000),
    tomorrow_priorities VARCHAR(1000),
    energy_level SMALLINT CHECK(energy_level BETWEEN 1 AND 5),
    focus_level SMALLINT CHECK(focus_level BETWEEN 1 AND 5),
    stress_level SMALLINT CHECK(stress_level BETWEEN 1 AND 5),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(owner_id,review_date)
);
CREATE TABLE distraction_entries (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id),
    focus_session_id BIGINT REFERENCES focus_sessions(id) ON DELETE SET NULL,
    category VARCHAR(60) NOT NULL,
    duration_minutes INTEGER NOT NULL DEFAULT 0 CHECK(duration_minutes BETWEEN 0 AND 1440),
    notes VARCHAR(500),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX distraction_owner_occurred_idx ON distraction_entries(owner_id,occurred_at DESC);
