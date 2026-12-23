CREATE TABLE portal_users (
    id UUID PRIMARY KEY,
    username VARCHAR(50) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    account_role VARCHAR(16) NOT NULL CHECK (account_role IN ('ADMIN', 'USER')),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    password_changed_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX ux_portal_users_username_ci
    ON portal_users (LOWER(username));
