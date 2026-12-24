-- Keeps people signed in when they refresh the page. Only a hash of each cookie is stored.
CREATE TABLE portal_sessions (
    token_hash VARCHAR(64) PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES portal_users (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX portal_sessions_user_id_idx ON portal_sessions (user_id);
