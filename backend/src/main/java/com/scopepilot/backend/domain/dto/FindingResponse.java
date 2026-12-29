package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.EvidenceType;
import com.scopepilot.backend.domain.enums.FindingStatus;
import com.scopepilot.backend.domain.enums.FindingType;
import com.scopepilot.backend.domain.enums.ResolvedStrategy;

import java.math.BigDecimal;

public record FindingResponse(
        Long id,
        Long projectId,
        FindingType type,
        EvidenceType evidenceType,
        String evidencePayload,
        BigDecimal confidence,
        BigDecimal estimatedHours,
        BigDecimal estimatedCost,
        Integer deadlineShiftDays,
        ResolvedStrategy resolvedStrategy,
        ResolvedStrategy commitmentResponseOption,
        Long firstCrossingMessageId,
        String evidenceMessageIds,
        FindingStatus status,
        String disclaimer
) {
}
