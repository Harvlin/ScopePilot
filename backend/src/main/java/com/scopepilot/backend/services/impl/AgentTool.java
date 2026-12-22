package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.domain.enums.ActionTier;

import java.util.Map;

public interface AgentTool {

    String name();

    ActionTier tier();

    AgentToolResult execute(AgentToolContext context, Map<String, Object> arguments) throws Exception;
}
