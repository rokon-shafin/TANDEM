-- Additive Study Notebook storage. Dated pages retain their original date and zone.
CREATE TABLE study_notebooks (
    id UUID PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id),
    title VARCHAR(160) NOT NULL,
    archived_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX study_notebooks_owner_idx ON study_notebooks(owner_id);

CREATE TABLE study_pages (
    id UUID PRIMARY KEY,
    notebook_id UUID NOT NULL REFERENCES study_notebooks(id),
    page_date DATE NOT NULL,
    zone_id VARCHAR(100) NOT NULL,
    revision BIGINT NOT NULL DEFAULT 0 CHECK (revision >= 0),
    archived_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    UNIQUE (notebook_id, page_date)
);

CREATE TABLE study_topics (
    id UUID PRIMARY KEY,
    page_id UUID NOT NULL REFERENCES study_pages(id),
    title VARCHAR(160) NOT NULL,
    notes VARCHAR(2000),
    sort_position INTEGER NOT NULL CHECK (sort_position >= 0),
    archived BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX study_topics_page_order_idx ON study_topics(page_id, sort_position, id);

CREATE TABLE study_completion_events (
    id UUID PRIMARY KEY,
    topic_id UUID NOT NULL REFERENCES study_topics(id),
    operation_id UUID NOT NULL,
    event_sequence INTEGER NOT NULL CHECK (event_sequence >= 0),
    action VARCHAR(10) NOT NULL CHECK (action IN ('COMPLETE', 'REOPEN')),
    occurred_at TIMESTAMPTZ NOT NULL,
    actor_id BIGINT NOT NULL REFERENCES users(id),
    UNIQUE (topic_id, operation_id),
    UNIQUE (topic_id, event_sequence)
);
