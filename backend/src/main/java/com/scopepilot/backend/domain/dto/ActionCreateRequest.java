package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.ActionType;
import com.scopepilot.backend.domain.enums.MessageTone;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ActionCreateRequest(
        @NotNull ActionType type,
        MessageTone tone,
        ResolvedStrategy strategy,
        @Size(max = 10000) String customDraftContent
) {
}
