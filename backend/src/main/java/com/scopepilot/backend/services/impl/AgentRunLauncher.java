package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.AgentRunResumeRequest;
import com.scopepilot.backend.domain.dto.AgentRunStartRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class AgentRunLauncher {

    private final AgentLoopService agentLoopService;

    public AgentRunLauncher(AgentLoopService agentLoopService) {
        this.agentLoopService = agentLoopService;
    }

    @Async("agentRunExecutor")
    public void launch(UUID runId, Long projectId, AgentRunStartRequest request) {
        agentLoopService.execute(runId, projectId, request);
    }

    @Async("agentRunExecutor")
    public void resume(
            UUID runId,
            Long projectId,
            AgentRunStartRequest originalRequest,
            AgentRunResumeRequest resumeRequest) {
        agentLoopService.resume(runId, projectId, originalRequest, resumeRequest);
    }
}
