package com.scopepilot.backend.domain.dto;

import java.time.LocalDateTime;

public record ActionApprovalResponse(
        ActionResponse action,
        String approvalToken,
        LocalDateTime tokenExpiresAt,
        String payloadHash,
        String disclaimer
) {
}
