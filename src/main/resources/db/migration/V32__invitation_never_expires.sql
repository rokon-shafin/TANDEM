-- Null expires_at means the invitation never expires; admin revokes to kill it.
ALTER TABLE invitations ALTER COLUMN expires_at DROP NOT NULL;
