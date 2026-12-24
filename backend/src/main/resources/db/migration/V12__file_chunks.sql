-- Files are kept in small pieces, because writing a large one at once can exhaust a small database server.
-- Files stored earlier stay in portal_file_contents and are still read from there.
CREATE TABLE portal_file_chunks (
    stored_filename VARCHAR(36) NOT NULL,
    position INTEGER NOT NULL,
    content BYTEA NOT NULL,
    PRIMARY KEY (stored_filename, position)
);

-- Most documents are already compressed, so trying again only costs processor time.
ALTER TABLE portal_file_chunks ALTER COLUMN content SET STORAGE EXTERNAL;
