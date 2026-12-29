package com.scopepilot.backend.domain.entities;

import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.TracePhase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "agent_runs")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AgentRun {

    @Id
    @Column(name = "run_id", nullable = false, columnDefinition = "BINARY(16)")
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(nullable = false, length = 1000)
    private String goal;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "input_payload", nullable = false, columnDefinition = "JSON")
    private String inputPayload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AgentRunStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_phase")
    private TracePhase currentPhase;

    @Column(name = "investigation_step_count", nullable = false)
    private Integer investigationStepCount;

    @Column(name = "action_step_count", nullable = false)
    private Integer actionStepCount;

    @Column(name = "total_step_count", nullable = false)
    private Integer totalStepCount;

    @Column(name = "max_budget", nullable = false)
    private Integer maxBudget;

    @Column(name = "used_budget", nullable = false)
    private Integer usedBudget;

    @Enumerated(EnumType.STRING)
    @Column(name = "phase")
    private TracePhase phase;

    @Column(name = "partial_result", nullable = false)
    private boolean partialResult;

    @Column(name = "partial_reason", columnDefinition = "TEXT")
    private String partialReason;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "output_tokens")
    private Integer outputTokens;

    @Column(name = "total_tokens")
    private Integer totalTokens;

    @Column(name = "total_duration_ms")
    private Long totalDurationMs;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
