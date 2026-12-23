-- Folders can contain folders. Names only have to be unique within the same parent.
ALTER TABLE portal_document_folders
    ADD COLUMN parent_id UUID REFERENCES portal_document_folders(id) ON DELETE RESTRICT;

DROP INDEX ux_portal_document_folders_name_ci;

CREATE UNIQUE INDEX ux_portal_document_folders_parent_name_ci
    ON portal_document_folders (parent_id, LOWER(name)) NULLS NOT DISTINCT;
