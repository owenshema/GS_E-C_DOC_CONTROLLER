-- Used only when PORTAL_STORAGE_TYPE=database, for hosts without a permanent disk.
CREATE TABLE portal_file_contents (
    stored_filename VARCHAR(36) PRIMARY KEY,
    content BYTEA NOT NULL
);
