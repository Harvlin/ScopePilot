package com.scopepilot.backend.services.impl;

import com.scopepilot.backend.exceptions.ApprovalRequiredException;
import com.scopepilot.backend.services.ApprovalTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class PhaseFourApprovalGate implements T2ApprovalGate {

    private final ApprovalTokenService approvalTokenService;

    @Override
    public void authorize(AgentToolContext context, String toolName, Map<String, Object> arguments) {
        Object actionIdObj = arguments.get("actionId");
        Object tokenObj = arguments.get("approvalToken");
        if (!(actionIdObj instanceof Number actionNumber) || !(tokenObj instanceof String token) || token.isBlank()) {
            throw new ApprovalRequiredException(
                    "T2 tool '" + toolName + "' requires actionId and a valid server-issued approvalToken");
        }
        String expectedHash = arguments.get("expectedPayloadHash") instanceof String hash ? hash : null;
        approvalTokenService.verifyAndConsumeT2(actionNumber.longValue(), token, expectedHash);
    }
}
