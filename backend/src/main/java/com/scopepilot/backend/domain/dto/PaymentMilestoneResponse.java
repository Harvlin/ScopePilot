package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record PaymentMilestoneResponse(
        Long id,
        Long projectId,
        String milestoneName,
        BigDecimal amount,
        LocalDate dueDate,
        PaymentStatus status,
        LocalDate paidDate
) {
}
