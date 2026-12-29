-- Existing blocks remain standalone when their source cannot be established reliably.
ALTER TABLE accountability_blocks
    ADD COLUMN source_activity_id BIGINT REFERENCES scheduled_activities(id) ON DELETE SET NULL;
CREATE UNIQUE INDEX accountability_source_occurrence_uq
    ON accountability_blocks(source_activity_id, block_date)
    WHERE source_activity_id IS NOT NULL;
