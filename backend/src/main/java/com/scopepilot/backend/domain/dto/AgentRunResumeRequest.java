package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.MessageTone;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AgentRunResumeRequest(
        @NotBlank @Size(max = 2000) String answer,
        ResolvedStrategy resolvedStrategy,
        MessageTone tone,
        @Size(max = 50) List<@NotBlank @Size(max = 500) String> impactItems
) {
}
