package com.scopepilot.backend.services;

import com.scopepilot.backend.domain.dto.AgentRunExportResponse;
import com.scopepilot.backend.domain.dto.AgentRunResumeRequest;
import com.scopepilot.backend.domain.dto.AgentRunResponse;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import com.scopepilot.backend.domain.dto.RunStepPollResponse;
import com.scopepilot.backend.domain.dto.TraceStepResponse;
import com.scopepilot.backend.domain.enums.AgentRunStatus;
import com.scopepilot.backend.domain.enums.TracePhase;

import java.util.UUID;

public interface AgentRunService {

    AgentRunResponse createRun(Long projectId, AgentRunStartRequest request);

    ResumedRun prepareResume(UUID runId, AgentRunResumeRequest request);

    AgentRunResponse getRun(UUID runId);

    AgentRunExportResponse exportRun(UUID runId);

    RunStepPollResponse pollSteps(UUID runId, int afterSequence);

    TraceStepResponse persistStep(UUID runId, TracePhase phase, String tool, String arguments,
                                  String resultSummary, String reasoning, long durationMs);

    void updateStatus(UUID runId, AgentRunStatus status, TracePhase phase, String errorMessage);

    default void markPartialCompletion(UUID runId, AgentRunStatus status, TracePhase phase, String partialReason) {
        updateStatus(runId, status, phase, partialReason);
    }

    default void recordRunMetrics(
            UUID runId,
            int promptTokens,
            int outputTokens,
            int totalTokens,
            long totalDurationMs) {
    }

    record ResumedRun(AgentRunResponse run, AgentRunStartRequest originalRequest) {
    }
}
