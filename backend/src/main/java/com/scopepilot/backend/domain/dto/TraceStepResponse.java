package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.TracePhase;

import java.util.UUID;

public record TraceStepResponse(
        Long id,
        UUID runId,
        TracePhase phase,
        Integer sequenceNo,
        String tool,
        String args,
        String resultSummary,
        String reasoning,
        Long durationMs
) {
}
