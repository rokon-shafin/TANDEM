-- Actor history is unknown for existing rows; leave both nullable and do not infer owner as creator.
ALTER TABLE tasks ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE goals ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE scheduled_activities ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE class_routines ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE habits ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE focus_sessions ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE journal_entries ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE attachments ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE daily_reviews ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE time_entries ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE weekly_plans ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE knowledge_items ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE learning_paths ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE quick_capture_items ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE distraction_entries ADD COLUMN created_by BIGINT REFERENCES users(id), ADD COLUMN updated_by BIGINT REFERENCES users(id);
ALTER TABLE challenges ADD COLUMN updated_by BIGINT REFERENCES users(id);
