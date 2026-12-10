ALTER TABLE staff ADD COLUMN recovery_code_hash VARCHAR(64);
ALTER TABLE staff ADD COLUMN credential_version BIGINT DEFAULT 0 NOT NULL;
