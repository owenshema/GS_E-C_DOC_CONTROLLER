CREATE TABLE portal_document_folders (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX ux_portal_document_folders_name_ci
    ON portal_document_folders (LOWER(name));

CREATE TABLE portal_documents (
    id UUID PRIMARY KEY,
    original_filename VARCHAR(255) NOT NULL,
    stored_filename VARCHAR(36) NOT NULL UNIQUE,
    content_type VARCHAR(255) NOT NULL,
    size_bytes BIGINT NOT NULL CHECK (size_bytes >= 0),
    uploaded_at TIMESTAMPTZ NOT NULL,
    folder_id UUID REFERENCES portal_document_folders(id) ON DELETE SET NULL
);

CREATE INDEX ix_portal_documents_uploaded_at
    ON portal_documents (uploaded_at DESC);

CREATE INDEX ix_portal_documents_folder_id
    ON portal_documents (folder_id);

INSERT INTO portal_document_folders (id, name, created_at)
VALUES ('00000000-0000-0000-0000-000000000001', 'General', CURRENT_TIMESTAMP);
