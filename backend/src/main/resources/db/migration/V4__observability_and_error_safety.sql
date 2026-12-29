ALTER TABLE agent_runs
    ADD COLUMN prompt_tokens INT NULL,
    ADD COLUMN output_tokens INT NULL,
    ADD COLUMN total_tokens INT NULL,
    ADD COLUMN total_duration_ms BIGINT NULL;
