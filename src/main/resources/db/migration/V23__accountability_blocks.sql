-- Accountability blocks: committed work windows with an outcome and an event history.
CREATE TABLE accountability_blocks (
    id BIGSERIAL PRIMARY KEY,
    block_key VARCHAR(64) NOT NULL UNIQUE,
    owner_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    block_date DATE NOT NULL,
    start_time TIME,
    end_time TIME,
    title VARCHAR(160) NOT NULL,
    category VARCHAR(60) NOT NULL DEFAULT 'Personal',
    state VARCHAR(24) NOT NULL DEFAULT 'SCHEDULED',
    outcome VARCHAR(24),
    response_deadline TIMESTAMPTZ,
    responded_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX accountability_blocks_owner_date_idx ON accountability_blocks(owner_id, block_date);

CREATE TABLE accountability_events (
    id BIGSERIAL PRIMARY KEY,
    block_id BIGINT NOT NULL REFERENCES accountability_blocks(id) ON DELETE CASCADE,
    type VARCHAR(40) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    actor VARCHAR(100),
    before VARCHAR(200),
    after VARCHAR(200)
);
CREATE INDEX accountability_events_block_idx ON accountability_events(block_id, occurred_at);
