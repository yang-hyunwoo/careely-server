CREATE TABLE member_profiles (
    user_id BIGINT PRIMARY KEY CHECK (user_id > 0),
    display_name VARCHAR(20),
    account_status VARCHAR(20) NOT NULL CHECK (account_status IN ('ACTIVE', 'SUSPENDED', 'DELETING', 'DELETED')),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);
