package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.MessageTone;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record AgentRunResumeRequest(
        @NotBlank @Size(max = 2000) String answer,
        ResolvedStrategy resolvedStrategy,
        MessageTone tone,
        @Size(max = 50) List<@NotBlank @Size(max = 500) String> impactItems,
        @Size(max = 500) String workType,
        @DecimalMin("0.01") BigDecimal estimatedHours,
        @Size(max = 200000) String supplementalText
) {
    public AgentRunResumeRequest(
            String answer,
            ResolvedStrategy resolvedStrategy,
            MessageTone tone,
            List<String> impactItems) {
        this(answer, resolvedStrategy, tone, impactItems, null, null, null);
    }
}
