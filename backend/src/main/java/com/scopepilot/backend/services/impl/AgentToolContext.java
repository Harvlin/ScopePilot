package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.dto.AgentRunStartRequest;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public record AgentToolContext(
        UUID runId,
        Long projectId,
        AgentRunStartRequest request,
        Map<String, Object> observations
) {
    public AgentToolContext(UUID runId, Long projectId, AgentRunStartRequest request) {
        this(runId, projectId, request, new ConcurrentHashMap<>());
    }
}
