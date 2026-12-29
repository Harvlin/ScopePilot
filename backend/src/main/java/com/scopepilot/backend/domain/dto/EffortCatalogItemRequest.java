package com.scopepilot.backend.domain.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record EffortCatalogItemRequest(
        @NotBlank @Size(max = 255) String category,
        @NotBlank @Size(max = 500) String description,
        @NotNull @DecimalMin("0.0") BigDecimal standardHours
) {
}
