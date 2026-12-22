package com.scopepilot.backend.domain.dto;

import java.math.BigDecimal;

public record RateCardItemResponse(
        Long id,
        Long projectId,
        String category,
        String description,
        BigDecimal standardHours
) {
}
