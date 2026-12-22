package com.scopepilot.backend.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ActionDraftUpdateRequest(
        @NotBlank @Size(max = 10000) String draftContent
) {
}
