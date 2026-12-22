package com.scopepilot.backend.domain.dto;

import tools.jackson.databind.JsonNode;
import com.scopepilot.backend.domain.enums.FindingType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record FindingCreateRequest(
        @NotNull FindingType type,
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") BigDecimal confidence,
        @NotNull JsonNode evidencePayload
) {
}
