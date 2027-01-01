ALTER TABLE projects
    ADD COLUMN owner_key VARCHAR(128) NOT NULL DEFAULT 'default',
    DROP INDEX uk_projects_demo_key,
    ADD CONSTRAINT uk_projects_owner_demo_key UNIQUE (owner_key, demo_key);

CREATE INDEX idx_projects_owner_key ON projects (owner_key);
