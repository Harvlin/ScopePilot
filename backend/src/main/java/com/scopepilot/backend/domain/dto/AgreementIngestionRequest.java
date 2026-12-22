package com.scopepilot.backend.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AgreementIngestionRequest(
        @NotBlank @Size(max = 255) String sourceName,
        @NotBlank @Size(max = 2000000) String documentText
) {
}
