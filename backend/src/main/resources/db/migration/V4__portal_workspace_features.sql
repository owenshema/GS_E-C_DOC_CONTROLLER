CREATE TABLE portal_departments (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX ux_portal_departments_name_ci
    ON portal_departments (LOWER(name));

CREATE TABLE portal_teams (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    department_id UUID NOT NULL REFERENCES portal_departments(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX ux_portal_teams_department_name_ci
    ON portal_teams (department_id, LOWER(name));

ALTER TABLE portal_documents
    ADD COLUMN description VARCHAR(2000) NOT NULL DEFAULT '',
    ADD COLUMN department_id UUID REFERENCES portal_departments(id) ON DELETE SET NULL;

CREATE INDEX ix_portal_documents_department_id
    ON portal_documents (department_id);

CREATE TABLE portal_notifications (
    id UUID PRIMARY KEY,
    recipient_id UUID NOT NULL REFERENCES portal_users(id) ON DELETE CASCADE,
    document_id UUID NOT NULL REFERENCES portal_documents(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL,
    read_at TIMESTAMPTZ,
    CONSTRAINT ux_portal_notifications_recipient_document UNIQUE (recipient_id, document_id)
);

CREATE INDEX ix_portal_notifications_recipient_created
    ON portal_notifications (recipient_id, created_at DESC);
