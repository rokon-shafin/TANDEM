-- Live location + screen-time sharing.
--
-- Consent is opt-in per subject: no sharing_consent row means both switches
-- are off, and a subject with consent off is invisible to everyone else,
-- including the Master Admin. sharing_permission rows are the Master Admin's
-- viewer -> subject grants per data type; the admin can be a subject so the
-- admin's own location/screen time can be shared with members by grant.
-- Location points are pruned opportunistically on upload after 30 days
-- (see SharingService.saveLocationPoints); there is no scheduled job.

CREATE TABLE sharing_consent (
    user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    location_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    screen_time_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE sharing_permission (
    viewer_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    subject_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type VARCHAR(32) NOT NULL CHECK (type IN
        ('LOCATION', 'SCREEN_TIME', 'TASKS', 'PLANNER', 'CALENDAR', 'FOCUS', 'HABITS')),
    allowed BOOLEAN NOT NULL DEFAULT FALSE,
    updated_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (viewer_id, subject_id, type),
    CONSTRAINT sharing_permission_no_self CHECK (viewer_id <> subject_id)
);
CREATE INDEX sharing_permission_subject_idx ON sharing_permission(subject_id, type);

CREATE TABLE location_point (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    lat DOUBLE PRECISION NOT NULL CHECK (lat BETWEEN -90 AND 90),
    lng DOUBLE PRECISION NOT NULL CHECK (lng BETWEEN -180 AND 180),
    accuracy DOUBLE PRECISION CHECK (accuracy IS NULL OR accuracy >= 0),
    battery INTEGER CHECK (battery IS NULL OR battery BETWEEN 0 AND 100),
    recorded_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX location_point_user_recorded_idx ON location_point(user_id, recorded_at);

CREATE TABLE screen_time_day (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    date DATE NOT NULL,
    total_minutes INTEGER NOT NULL DEFAULT 0 CHECK (total_minutes BETWEEN 0 AND 1440),
    unlocks INTEGER NOT NULL DEFAULT 0 CHECK (unlocks >= 0),
    PRIMARY KEY (user_id, date)
);

CREATE TABLE screen_time_app (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    date DATE NOT NULL,
    package_name VARCHAR(255) NOT NULL,
    app_name VARCHAR(255),
    minutes INTEGER NOT NULL DEFAULT 0 CHECK (minutes BETWEEN 0 AND 1440),
    PRIMARY KEY (user_id, date, package_name)
);
