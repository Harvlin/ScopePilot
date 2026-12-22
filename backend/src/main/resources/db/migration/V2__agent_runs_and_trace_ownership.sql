CREATE TABLE agent_runs (
    run_id                    BINARY(16)   NOT NULL,
    project_id                BIGINT       NOT NULL,
    goal                      VARCHAR(1000) NOT NULL,
    input_payload             JSON         NOT NULL,
    status                    VARCHAR(32)  NOT NULL,
    current_phase             VARCHAR(32)  NULL,
    investigation_step_count  INT          NOT NULL DEFAULT 0,
    action_step_count         INT          NOT NULL DEFAULT 0,
    total_step_count          INT          NOT NULL DEFAULT 0,
    error_message             TEXT         NULL,
    created_at                DATETIME(6)  NOT NULL,
    updated_at                DATETIME(6)  NOT NULL,
    PRIMARY KEY (run_id),
    CONSTRAINT fk_agent_runs_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT ck_agent_runs_status CHECK (status IN ('QUEUED', 'RUNNING', 'WAITING_FOR_USER', 'COMPLETED', 'FAILED')),
    CONSTRAINT ck_agent_runs_phase CHECK (current_phase IS NULL OR current_phase IN ('INVESTIGATION', 'ACTION')),
    CONSTRAINT ck_agent_runs_step_counts CHECK (
        investigation_step_count BETWEEN 0 AND 6
        AND action_step_count BETWEEN 0 AND 6
        AND total_step_count BETWEEN 0 AND 12
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE trace_steps
    ADD COLUMN project_id BIGINT NULL AFTER run_id,
    ADD CONSTRAINT fk_trace_steps_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE;
