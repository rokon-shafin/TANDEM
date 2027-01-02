ALTER TABLE member_data_visibility
    ADD COLUMN can_create BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN can_edit BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN can_delete BOOLEAN NOT NULL DEFAULT FALSE;

-- Existing cross-account rules were read visibility only. Keep them read-only
-- until an Admin explicitly grants the additional operation rights.
