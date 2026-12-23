-- Set while a new user has not yet created a password. Only a hash of the emailed link's code is kept.
ALTER TABLE portal_users
    ADD COLUMN invite_token_hash VARCHAR(64) UNIQUE,
    ADD COLUMN invite_expires_at TIMESTAMPTZ;
