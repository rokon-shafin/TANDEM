ALTER TABLE tasks ADD COLUMN hidden_from_members BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE goals ADD COLUMN hidden_from_members BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE goals ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE challenges ADD COLUMN hidden_from_members BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE challenges ADD COLUMN deleted_at TIMESTAMPTZ;
ALTER TABLE journal_entries ADD COLUMN hidden_from_members BOOLEAN NOT NULL DEFAULT TRUE;

CREATE INDEX tasks_member_visibility_idx ON tasks(hidden_from_members, owner_id) WHERE deleted_at IS NULL;
CREATE INDEX goals_member_visibility_idx ON goals(hidden_from_members, owner_id) WHERE deleted_at IS NULL;
CREATE INDEX challenges_member_visibility_idx ON challenges(hidden_from_members, created_by) WHERE deleted_at IS NULL;
