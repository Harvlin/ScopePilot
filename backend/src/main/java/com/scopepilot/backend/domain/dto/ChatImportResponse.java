package com.scopepilot.backend.domain.dto;

import java.util.List;

public record ChatImportResponse(
        Long projectId,
        int parsedCount,
        int insertedCount,
        int duplicateCount,
        int skippedLineCount,
        List<MessageResponse> insertedMessages
) {
}
