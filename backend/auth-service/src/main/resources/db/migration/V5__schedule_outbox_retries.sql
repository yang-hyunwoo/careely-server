ALTER TABLE event_outbox ADD COLUMN next_attempt_at TIMESTAMP WITH TIME ZONE;
UPDATE event_outbox SET next_attempt_at = created_at;
ALTER TABLE event_outbox ALTER COLUMN next_attempt_at SET NOT NULL;

DROP INDEX idx_event_outbox_status_created_at;
CREATE INDEX idx_event_outbox_due ON event_outbox(event_type, status, next_attempt_at, id);
