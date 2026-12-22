package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.ReminderStatus;
import com.scopepilot.backend.domain.enums.ReminderType;

import java.time.LocalDateTime;

public record ReminderResponse(
        Long id,
        Long projectId,
        ReminderType type,
        LocalDateTime scheduledAt,
        ReminderStatus status
) {
}
