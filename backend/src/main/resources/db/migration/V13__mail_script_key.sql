-- The portal signs the emails it hands to scripts/gmail-sender.gs with this key, created on first use.
CREATE TABLE mail_script_key (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    private_key BYTEA NOT NULL
);
