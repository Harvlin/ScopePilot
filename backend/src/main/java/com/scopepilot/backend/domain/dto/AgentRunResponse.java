package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.TracePhase;

import java.time.LocalDateTime;
import java.util.UUID;

public record AgentRunResponse(
        UUID runId,
        Long projectId,
        String goal,
        AgentRunStatus status,
        TracePhase currentPhase,
        TracePhase phase,
        int investigationStepCount,
        int actionStepCount,
        int totalStepCount,
        int maxBudget,
        int usedBudget,
        int remainingBudget,
        boolean partialResult,
        String partialReason,
        Integer promptTokens,
        Integer outputTokens,
        Integer totalTokens,
        Long totalDurationMs,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String errorMessage,
        String disclaimer
) {
    public AgentRunResponse(
            UUID runId,
            Long projectId,
            String goal,
            AgentRunStatus status,
            TracePhase currentPhase,
            int investigationStepCount,
            int actionStepCount,
            int totalStepCount,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            String errorMessage,
            String disclaimer) {
        this(runId, projectId, goal, status, currentPhase, currentPhase,
                investigationStepCount, actionStepCount, totalStepCount,
                25, totalStepCount, Math.max(0, 25 - totalStepCount),
                false, null, 0, 0, 0, null,
                createdAt, updatedAt, errorMessage, disclaimer);
    }
}
