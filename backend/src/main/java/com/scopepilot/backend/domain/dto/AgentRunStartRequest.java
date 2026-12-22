package com.scopepilot.backend.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record AgentRunStartRequest(
        @NotBlank @Size(max = 1000) String goal,
        @Size(max = 2000000) String documentText,
        @Size(max = 255) String chatKeyword,
        @Size(max = 50) List<@NotBlank @Size(max = 500) String> impactItems
) {
}
