-- Null for documents uploaded before the uploader was recorded.
ALTER TABLE portal_documents
    ADD COLUMN uploaded_by_id UUID REFERENCES portal_users(id) ON DELETE SET NULL;
