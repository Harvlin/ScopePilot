package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.FindingType;

import java.math.BigDecimal;
import java.util.List;

public record HiddenBillResponse(
        Long projectId,
        BigDecimal totalUnbilledHours,
        BigDecimal totalExtraCost,
        int maxDeadlineShiftDays,
        int findingCount,
        List<TypeBreakdown> breakdownByType,
        String disclaimer
) {
    public record TypeBreakdown(
            FindingType type,
            int count,
            BigDecimal hours,
            BigDecimal cost,
            int maxDeadlineShiftDays
    ) {
    }
}
