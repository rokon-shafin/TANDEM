ALTER TABLE users
    ADD COLUMN feature_access TEXT NOT NULL DEFAULT 'ALL';

ALTER TABLE invitations
    ADD COLUMN allowed_features TEXT NOT NULL DEFAULT 'ALL';
