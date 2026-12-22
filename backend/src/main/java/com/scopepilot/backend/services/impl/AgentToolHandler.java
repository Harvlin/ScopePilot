package com.scopepilot.backend.services.impl;

import java.util.Map;

@FunctionalInterface
public interface AgentToolHandler {

    AgentToolResult execute(AgentToolContext context, Map<String, Object> arguments) throws Exception;
}
