package com.scopepilot.backend.domain.dto;

public record AgreementIngestionResponse(
        Long projectId,
        String sourceName,
        String status,
        int textLength,
        String message
) {
}
