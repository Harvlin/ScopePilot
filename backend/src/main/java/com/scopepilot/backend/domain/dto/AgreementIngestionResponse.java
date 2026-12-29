package com.scopepilot.backend.domain.dto;

import java.util.List;

public record AgreementIngestionResponse(
        Long projectId,
        String sourceName,
        String status,
        int textLength,
        int pageCount,
        String message,
        List<AgreementItemResponse> extractedItems,
        String disclaimer
) {
}
