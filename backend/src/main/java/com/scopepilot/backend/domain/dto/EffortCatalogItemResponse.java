package com.scopepilot.backend.domain.dto;

import java.math.BigDecimal;

public record EffortCatalogItemResponse(
        Long id,
        Long projectId,
        String category,
        String workType,
        String description,
        BigDecimal standardHours
) {
}
