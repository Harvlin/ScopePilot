package com.scopepilot.backend.domain.dto;

import java.time.LocalDate;
import java.util.List;

public record ActionExecutionResponse(
        ActionResponse action,
        boolean executed,
        String fallbackChannel,
        String waMeUrl,
        String copyPasteText,
        Integer attempts,
        LocalDate updatedDeadline,
        List<ReminderResponse> rescheduledReminders,
        Integer pdfSizeBytes,
        String errorMessage,
        String disclaimer
) {
}
