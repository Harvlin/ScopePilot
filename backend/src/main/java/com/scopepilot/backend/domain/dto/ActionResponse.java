package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.ActionStatus;
import com.scopepilot.backend.domain.enums.ActionTier;
import com.scopepilot.backend.domain.enums.ActionType;

import java.time.LocalDateTime;

public record ActionResponse(
        Long id,
        Long findingId,
        ActionType type,
        String draftContent,
        ActionTier tier,
        ActionStatus status,
        String payloadHash,
        LocalDateTime tokenExpiresAt,
        LocalDateTime approvedAt,
        String waMeUrl,
        String errorMessage,
        String disclaimer
) {
}
