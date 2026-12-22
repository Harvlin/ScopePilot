package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.ProjectStatus;

import java.math.BigDecimal;

public record ProjectResponse(
        Long id,
        String name,
        String clientName,
        BigDecimal hourlyRate,
        ProjectStatus status,
        boolean demo
) {
}
