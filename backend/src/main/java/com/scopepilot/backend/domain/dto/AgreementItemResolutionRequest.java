package com.scopepilot.backend.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AgreementItemResolutionRequest(
        @NotBlank @Size(max = 1000) String answer
) {
}
