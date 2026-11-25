CREATE TABLE member_data_visibility (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    viewer_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    module VARCHAR(32) NOT NULL,
    can_view BOOLEAN NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT member_data_visibility_pair_module_unique UNIQUE (owner_id, viewer_id, module),
    CONSTRAINT member_data_visibility_no_self CHECK (owner_id <> viewer_id)
);
CREATE INDEX member_data_visibility_viewer_idx ON member_data_visibility(viewer_id, module);
