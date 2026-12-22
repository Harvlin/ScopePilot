package com.scopepilot.backend.services.impl;

import java.util.Map;

public interface T2ApprovalGate {

    void authorize(AgentToolContext context, String toolName, Map<String, Object> arguments);
}
