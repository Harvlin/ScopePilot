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
        int investigationStepCount,
        int actionStepCount,
        int totalStepCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String errorMessage,
        String disclaimer
) {
}
