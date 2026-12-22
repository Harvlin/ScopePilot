-- Baseline schema for ScopePilot (MySQL 8.4, InnoDB, utf8mb4).
-- Column types must stay aligned with JPA entities: ddl-auto=validate compares them at startup.
-- Enum domains are enforced with CHECK constraints (MySQL 8.0.16+ enforces them).

CREATE TABLE projects (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    name         VARCHAR(255)  NOT NULL,
    client_name  VARCHAR(255)  NOT NULL,
    hourly_rate  DECIMAL(12,2) NOT NULL,
    status       VARCHAR(32)   NOT NULL,
    is_demo      BIT(1)        NOT NULL DEFAULT b'0',
    demo_key     VARCHAR(255)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_projects_demo_key UNIQUE (demo_key),
    CONSTRAINT ck_projects_hourly_rate CHECK (hourly_rate >= 0),
    CONSTRAINT ck_projects_status CHECK (status IN ('ACTIVE', 'COMPLETED', 'ARCHIVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE rate_card_items (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    project_id     BIGINT        NOT NULL,
    category       VARCHAR(255)  NOT NULL,
    description    VARCHAR(500)  NOT NULL,
    standard_hours DECIMAL(6,2)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_rate_card_items_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT ck_rate_card_items_hours CHECK (standard_hours >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE agreement_items (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    project_id          BIGINT        NOT NULL,
    type                VARCHAR(32)   NOT NULL,
    value               VARCHAR(1000) NOT NULL,
    source_quote        TEXT          NOT NULL,
    page                INT           NOT NULL,
    confirmation_status VARCHAR(32)   NOT NULL,
    revisions_used      INT           NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_agreement_items_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT ck_agreement_items_type CHECK (type IN ('DELIVERABLE', 'REVISION_LIMIT', 'PRICE', 'MILESTONE', 'DEADLINE', 'PAYMENT')),
    CONSTRAINT ck_agreement_items_confirmation CHECK (confirmation_status IN ('PENDING', 'CONFIRMED', 'AMBIGUOUS')),
    CONSTRAINT ck_agreement_items_page CHECK (page > 0),
    CONSTRAINT ck_agreement_items_revisions CHECK (revisions_used IS NULL OR revisions_used >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE payment_milestones (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    project_id     BIGINT        NOT NULL,
    milestone_name VARCHAR(255)  NOT NULL,
    amount         DECIMAL(14,2) NOT NULL,
    due_date       DATE          NOT NULL,
    status         VARCHAR(32)   NOT NULL,
    paid_date      DATE          NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_payment_milestones_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT ck_payment_milestones_status CHECK (status IN ('UNPAID', 'PAID')),
    CONSTRAINT ck_payment_milestones_amount CHECK (amount >= 0),
    CONSTRAINT ck_payment_milestones_paid_date CHECK (status <> 'PAID' OR paid_date IS NOT NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE messages (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    project_id BIGINT       NOT NULL,
    sent_at    DATETIME(6)  NOT NULL,
    sender     VARCHAR(32)  NOT NULL,
    content    TEXT         NOT NULL,
    source_id  VARCHAR(255) NULL,
    dedup_hash VARCHAR(64)  NOT NULL,
    PRIMARY KEY (id),
    -- Idempotent ingestion: the same chat message cannot be stored twice per project.
    CONSTRAINT uk_messages_project_dedup UNIQUE (project_id, dedup_hash),
    CONSTRAINT fk_messages_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT ck_messages_sender CHECK (sender IN ('FREELANCER', 'CLIENT'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE findings (
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    project_id           BIGINT        NOT NULL,
    type                 VARCHAR(32)   NOT NULL,
    evidence_type        VARCHAR(32)   NULL,
    evidence_payload     JSON          NULL,
    confidence           DECIMAL(4,3)  NOT NULL,
    estimated_hours      DECIMAL(8,2)  NULL,
    estimated_cost       DECIMAL(14,2) NULL,
    deadline_shift_days  INT           NOT NULL,
    resolved_strategy    VARCHAR(32)   NULL,
    status               VARCHAR(32)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_findings_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT ck_findings_type CHECK (type IN ('OUT_OF_SCOPE', 'REVISION_OVERAGE', 'LATE_PAYMENT', 'DEADLINE_SHIFT', 'IMPLICIT_COMMITMENT', 'AMBIGUOUS')),
    CONSTRAINT ck_findings_evidence_type CHECK (evidence_type IS NULL OR evidence_type IN ('OUT_OF_SCOPE', 'REVISION_OVERAGE', 'LATE_PAYMENT', 'DEADLINE_SHIFT', 'IMPLICIT_COMMITMENT')),
    CONSTRAINT ck_findings_confidence CHECK (confidence BETWEEN 0 AND 1),
    CONSTRAINT ck_findings_resolved_strategy CHECK (resolved_strategy IS NULL OR resolved_strategy IN ('ABSORB_AND_LOG', 'LIGHTLY_NEGOTIATE', 'POLITELY_RESET')),
    CONSTRAINT ck_findings_status CHECK (status IN ('OPEN', 'RESOLVED', 'DISMISSED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE actions (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    finding_id       BIGINT        NOT NULL,
    type             VARCHAR(64)   NOT NULL,
    draft_content    TEXT          NULL,
    tier             VARCHAR(8)    NOT NULL,
    status           VARCHAR(32)   NOT NULL,
    payload_hash     VARCHAR(64)   NULL,
    approval_token_id VARCHAR(36)  NULL,
    token_expires_at DATETIME(6)   NULL,
    approved_at      DATETIME(6)   NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_actions_finding FOREIGN KEY (finding_id) REFERENCES findings (id) ON DELETE CASCADE,
    CONSTRAINT ck_actions_type CHECK (type IN ('DRAFT_CHANGE_ORDER', 'DRAFT_MESSAGE', 'SCHEDULE_REMINDER', 'SEND_EMAIL', 'FINALIZE_CHANGE_ORDER', 'UPDATE_LEDGER')),
    CONSTRAINT ck_actions_tier CHECK (tier IN ('T0', 'T1', 'T2')),
    CONSTRAINT ck_actions_status CHECK (status IN ('DRAFT', 'APPROVED', 'EXECUTED', 'REJECTED', 'FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE trace_steps (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    run_id         BINARY(16)   NOT NULL,
    phase          VARCHAR(32)  NOT NULL,
    sequence_no    INT          NOT NULL,
    tool           VARCHAR(255) NOT NULL,
    args           JSON         NULL,
    result_summary TEXT         NULL,
    reasoning      TEXT         NULL,
    duration_ms    BIGINT       NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_trace_steps_run_sequence UNIQUE (run_id, sequence_no),
    CONSTRAINT ck_trace_steps_phase CHECK (phase IN ('INVESTIGATION', 'ACTION'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE reminders (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    project_id   BIGINT      NOT NULL,
    type         VARCHAR(32) NOT NULL,
    scheduled_at DATETIME(6) NOT NULL,
    status       VARCHAR(32) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_reminders_project FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    CONSTRAINT ck_reminders_type CHECK (type IN ('INVOICE', 'DEADLINE', 'FOLLOW_UP')),
    CONSTRAINT ck_reminders_status CHECK (status IN ('SCHEDULED', 'SENT', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
