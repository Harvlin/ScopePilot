package com.scopepilot.backend.services.impl;

import java.util.Map;

public record AgentToolResult(
        String summary,
        Map<String, Object> data,
        boolean requiresUserInput,
        String userQuestion
) {
    public AgentToolResult(String summary, Map<String, Object> data) {
        this(summary, data, false, null);
    }
}
