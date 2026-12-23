ALTER TABLE portal_users
    ADD COLUMN display_name VARCHAR(80),
    ADD COLUMN email VARCHAR(254),
    ADD COLUMN preferred_language VARCHAR(5) NOT NULL DEFAULT 'en';

UPDATE portal_users
SET display_name = username
WHERE display_name IS NULL;

ALTER TABLE portal_users
    ALTER COLUMN display_name SET NOT NULL;
