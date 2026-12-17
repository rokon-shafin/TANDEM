CREATE TABLE achievements (
 id BIGSERIAL PRIMARY KEY, code VARCHAR(60) NOT NULL UNIQUE, title VARCHAR(120) NOT NULL,
 description VARCHAR(500) NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE user_achievements (
 id BIGSERIAL PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users(id), achievement_id BIGINT NOT NULL REFERENCES achievements(id),
 earned_at TIMESTAMPTZ NOT NULL DEFAULT now(), UNIQUE(user_id,achievement_id)
);
CREATE INDEX user_achievements_user_earned_idx ON user_achievements(user_id,earned_at DESC);

CREATE TABLE attachments (
 id BIGSERIAL PRIMARY KEY, task_id BIGINT REFERENCES tasks(id), goal_id BIGINT REFERENCES goals(id), owner_id BIGINT NOT NULL REFERENCES users(id),
 original_name VARCHAR(255) NOT NULL, stored_name VARCHAR(80) NOT NULL UNIQUE, media_type VARCHAR(120) NOT NULL,
 size_bytes BIGINT NOT NULL CHECK(size_bytes>0 AND size_bytes<=10485760), created_at TIMESTAMPTZ NOT NULL DEFAULT now(), deleted_at TIMESTAMPTZ,
 CHECK ((task_id IS NOT NULL)::integer + (goal_id IS NOT NULL)::integer = 1)
);
CREATE INDEX attachments_task_idx ON attachments(task_id) WHERE deleted_at IS NULL;
CREATE INDEX attachments_goal_idx ON attachments(goal_id) WHERE deleted_at IS NULL;
