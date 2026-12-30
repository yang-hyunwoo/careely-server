CREATE TABLE member_profile_creation_events (
    event_id BIGINT PRIMARY KEY CHECK (event_id > 0)
);
