package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.PaymentStatus;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record PaymentMilestoneStatusRequest(
        @NotNull PaymentStatus status,
        LocalDate dueDate
) {
}
