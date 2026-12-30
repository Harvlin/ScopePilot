package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.exceptions.ApprovalRequiredException;

import java.util.Map;

public class DenyByDefaultApprovalGate implements T2ApprovalGate {

    @Override
    public void authorize(AgentToolContext context, String toolName, Map<String, Object> arguments) {
        throw new ApprovalRequiredException(
                "T2 tool '" + toolName + "' is disabled until a server-issued approval token is supplied");
    }
}
