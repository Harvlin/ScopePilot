package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.MessageTone;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;
import jakarta.validation.constraints.NotNull;

public record StrategySelectionRequest(
        @NotNull ResolvedStrategy strategy,
        MessageTone tone
) {
}
