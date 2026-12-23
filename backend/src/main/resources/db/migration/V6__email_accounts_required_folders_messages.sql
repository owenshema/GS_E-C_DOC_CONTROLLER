-- Usernames are email addresses, which can be up to 254 characters.
ALTER TABLE portal_users
    ALTER COLUMN username TYPE VARCHAR(254);

-- Every document belongs to a folder. File any unfiled documents under "General".
INSERT INTO portal_document_folders (id, name, created_at)
SELECT gen_random_uuid(), 'General', CURRENT_TIMESTAMP
WHERE EXISTS (SELECT 1 FROM portal_documents WHERE folder_id IS NULL)
  AND NOT EXISTS (SELECT 1 FROM portal_document_folders WHERE LOWER(name) = 'general');

UPDATE portal_documents
SET folder_id = (SELECT id FROM portal_document_folders WHERE LOWER(name) = 'general')
WHERE folder_id IS NULL;

ALTER TABLE portal_documents
    DROP CONSTRAINT portal_documents_folder_id_fkey,
    ALTER COLUMN folder_id SET NOT NULL,
    ADD CONSTRAINT portal_documents_folder_id_fkey
        FOREIGN KEY (folder_id) REFERENCES portal_document_folders(id) ON DELETE RESTRICT;

CREATE TABLE portal_messages (
    id UUID PRIMARY KEY,
    sender_id UUID NOT NULL REFERENCES portal_users(id),
    subject VARCHAR(200) NOT NULL,
    body VARCHAR(10000) NOT NULL,
    sent_at TIMESTAMPTZ NOT NULL,
    email_status VARCHAR(16) NOT NULL
        CHECK (email_status IN ('PENDING', 'SENT', 'FAILED', 'NOT_CONFIGURED', 'NOT_NEEDED')),
    attachment_filename VARCHAR(255),
    attachment_stored_filename VARCHAR(36) UNIQUE,
    attachment_content_type VARCHAR(255),
    attachment_size_bytes BIGINT
);

CREATE INDEX ix_portal_messages_sender_sent
    ON portal_messages (sender_id, sent_at DESC);

CREATE TABLE portal_message_recipients (
    id UUID PRIMARY KEY,
    message_id UUID NOT NULL REFERENCES portal_messages(id) ON DELETE CASCADE,
    user_id UUID REFERENCES portal_users(id),
    address VARCHAR(254) NOT NULL,
    read_at TIMESTAMPTZ
);

CREATE INDEX ix_portal_message_recipients_user
    ON portal_message_recipients (user_id);

CREATE INDEX ix_portal_message_recipients_message
    ON portal_message_recipients (message_id);
