-- Null for folders created before the creator was recorded.
ALTER TABLE portal_document_folders
    ADD COLUMN created_by_id UUID REFERENCES portal_users(id) ON DELETE SET NULL;
