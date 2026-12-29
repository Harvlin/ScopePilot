package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record AgreementItemCreateRequest(
        @NotNull AgreementItemType type,
        @NotBlank @Size(max = 1000) String value,
        @NotBlank String sourceQuote,
        @NotNull @Positive Integer page,
        ConfirmationStatus confirmationStatus,
        @PositiveOrZero Integer revisionsUsed
) {
}
