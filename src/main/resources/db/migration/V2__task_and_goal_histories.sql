CREATE TABLE task_history (
 id BIGSERIAL PRIMARY KEY,
 task_id BIGINT NOT NULL REFERENCES tasks(id),
 actor_id BIGINT NOT NULL REFERENCES users(id),
 action VARCHAR(40) NOT NULL,
 old_value VARCHAR(200),
 new_value VARCHAR(200),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX task_history_task_created_idx ON task_history(task_id,created_at DESC);

CREATE TABLE goal_milestones (
 id BIGSERIAL PRIMARY KEY,
 goal_id BIGINT NOT NULL REFERENCES goals(id),
 title VARCHAR(160) NOT NULL,
 description VARCHAR(1000),
 target_date DATE,
 completed BOOLEAN NOT NULL DEFAULT FALSE,
 completed_by BIGINT REFERENCES users(id),
 completed_at TIMESTAMPTZ,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX goal_milestones_goal_target_idx ON goal_milestones(goal_id,target_date);

CREATE TABLE goal_progress_history (
 id BIGSERIAL PRIMARY KEY,
 goal_id BIGINT NOT NULL REFERENCES goals(id),
 actor_id BIGINT NOT NULL REFERENCES users(id),
 previous_progress INTEGER NOT NULL CHECK(previous_progress BETWEEN 0 AND 100),
 new_progress INTEGER NOT NULL CHECK(new_progress BETWEEN 0 AND 100),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX goal_progress_history_goal_created_idx ON goal_progress_history(goal_id,created_at DESC);
