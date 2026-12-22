package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.enums.ActionTier;

public record FunctionalAgentTool(
        String name,
        ActionTier tier,
        AgentToolHandler handler
) implements AgentTool {

    @Override
    public AgentToolResult execute(AgentToolContext context, java.util.Map<String, Object> arguments)
            throws Exception {
        return handler.execute(context, arguments);
    }
}
