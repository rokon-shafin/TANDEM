CREATE TABLE focus_sessions (
 id BIGSERIAL PRIMARY KEY, owner_id BIGINT NOT NULL REFERENCES users(id), session_type VARCHAR(20) NOT NULL,
 planned_seconds INTEGER NOT NULL CHECK(planned_seconds BETWEEN 0 AND 14400), elapsed_seconds INTEGER NOT NULL DEFAULT 0 CHECK(elapsed_seconds>=0),
 started_at TIMESTAMPTZ NOT NULL DEFAULT now(), completed_at TIMESTAMPTZ
);
CREATE INDEX focus_sessions_owner_started_idx ON focus_sessions(owner_id,started_at DESC);

CREATE TABLE journal_entries (
 id BIGSERIAL PRIMARY KEY, owner_id BIGINT NOT NULL REFERENCES users(id), entry_date DATE NOT NULL,
 title VARCHAR(160) NOT NULL, content TEXT NOT NULL, mood VARCHAR(20), created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 updated_at TIMESTAMPTZ NOT NULL DEFAULT now(), deleted_at TIMESTAMPTZ
);
CREATE INDEX journal_entries_owner_date_idx ON journal_entries(owner_id,entry_date DESC) WHERE deleted_at IS NULL;

CREATE TABLE challenges (
 id BIGSERIAL PRIMARY KEY, created_by BIGINT NOT NULL REFERENCES users(id), title VARCHAR(160) NOT NULL,
 description VARCHAR(2000), target_value INTEGER NOT NULL CHECK(target_value>0), unit VARCHAR(40) NOT NULL,
 start_date DATE NOT NULL, end_date DATE NOT NULL, active BOOLEAN NOT NULL DEFAULT TRUE,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(), CHECK(end_date>=start_date)
);
CREATE INDEX challenges_dates_idx ON challenges(start_date,end_date);

CREATE TABLE challenge_participants (
 id BIGSERIAL PRIMARY KEY, challenge_id BIGINT NOT NULL REFERENCES challenges(id), user_id BIGINT NOT NULL REFERENCES users(id),
 progress INTEGER NOT NULL DEFAULT 0 CHECK(progress>=0), joined_at TIMESTAMPTZ NOT NULL DEFAULT now(), updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 UNIQUE(challenge_id,user_id)
);
CREATE INDEX challenge_leaderboard_idx ON challenge_participants(challenge_id,progress DESC);

CREATE TABLE notifications (
 id BIGSERIAL PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users(id), title VARCHAR(160) NOT NULL,
 body VARCHAR(1000) NOT NULL, link VARCHAR(500), notification_type VARCHAR(40) NOT NULL,
 dedupe_key VARCHAR(200), read_at TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX notifications_user_created_idx ON notifications(user_id,created_at DESC);
CREATE UNIQUE INDEX notifications_dedupe_unique_idx ON notifications(user_id,dedupe_key) WHERE dedupe_key IS NOT NULL;
