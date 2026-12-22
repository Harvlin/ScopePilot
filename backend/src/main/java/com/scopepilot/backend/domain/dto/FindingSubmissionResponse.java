package com.scopepilot.backend.domain.dto;

public record FindingSubmissionResponse(
        FindingResponse finding,
        boolean requiresUserInput,
        String question,
        String disclaimer
) {
}
