package com.scopepilot.backend.domain.dto;

import java.util.List;

public record RunStepPollResponse(
        AgentRunResponse run,
        List<TraceStepResponse> steps
) {
}
