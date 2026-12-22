package com.scopepilot.backend.domain.dto;

import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ActionExecuteRequest(
        @Size(max = 64) String approvalToken,
        @Size(max = 64) String expectedPayloadHash,
        @Size(max = 255) String recipientEmail,
        @Size(max = 32) String recipientPhone,
        Integer simulateEmailFailures,
        UUID runId
) {
}
