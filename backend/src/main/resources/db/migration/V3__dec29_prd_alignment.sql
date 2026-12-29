ALTER TABLE findings
    ADD COLUMN first_crossing_message_id BIGINT NULL,
    ADD COLUMN evidence_message_ids JSON NULL,
    ADD COLUMN commitment_response_option VARCHAR(32) NULL,
    ADD CONSTRAINT ck_findings_commitment_option CHECK (
        commitment_response_option IS NULL
        OR commitment_response_option IN ('ABSORB_AND_LOG', 'LIGHTLY_NEGOTIATE', 'POLITELY_RESET')
    );

ALTER TABLE actions
    ADD COLUMN wa_me_url TEXT NULL,
    ADD COLUMN error_message TEXT NULL;

ALTER TABLE agent_runs
    DROP CHECK ck_agent_runs_phase,
    DROP CHECK ck_agent_runs_step_counts,
    ADD COLUMN max_budget INT NOT NULL DEFAULT 25,
    ADD COLUMN used_budget INT NOT NULL DEFAULT 0,
    ADD COLUMN phase VARCHAR(32) NULL,
    ADD COLUMN partial_result BIT(1) NOT NULL DEFAULT b'0',
    ADD COLUMN partial_reason TEXT NULL,
    ADD CONSTRAINT ck_agent_runs_phase CHECK (
        current_phase IS NULL
        OR current_phase IN ('INVESTIGATION', 'ACTION', 'TRIAGE', 'VERIFICATION', 'IMPACT_AND_ACTION')
    ),
    ADD CONSTRAINT ck_agent_runs_dec29_phase CHECK (
        phase IS NULL
        OR phase IN ('INVESTIGATION', 'ACTION', 'TRIAGE', 'VERIFICATION', 'IMPACT_AND_ACTION')
    ),
    ADD CONSTRAINT ck_agent_runs_step_counts CHECK (
        investigation_step_count >= 0
        AND action_step_count >= 0
        AND total_step_count BETWEEN 0 AND 25
        AND max_budget > 0
        AND used_budget BETWEEN 0 AND max_budget
    );

ALTER TABLE trace_steps
    DROP CHECK ck_trace_steps_phase,
    ADD COLUMN remaining_budget INT NULL,
    ADD CONSTRAINT ck_trace_steps_phase CHECK (
        phase IN ('INVESTIGATION', 'ACTION', 'TRIAGE', 'VERIFICATION', 'IMPACT_AND_ACTION')
    );

CREATE TABLE approval_tokens (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    action_id    BIGINT      NOT NULL,
    token_hash   VARCHAR(64) NOT NULL,
    content_hash VARCHAR(64) NOT NULL,
    issued_at    DATETIME(6) NOT NULL,
    expires_at   DATETIME(6) NOT NULL,
    used_at      DATETIME(6) NULL,
    used         BIT(1)      NOT NULL DEFAULT b'0',
    PRIMARY KEY (id),
    CONSTRAINT uk_approval_tokens_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_approval_tokens_action FOREIGN KEY (action_id) REFERENCES actions (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
