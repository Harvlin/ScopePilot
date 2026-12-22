package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.AgreementItemType;

public record AgreementClarificationResponse(
        Long agreementItemId,
        AgreementItemType type,
        String currentValue,
        String sourceQuote,
        Integer page,
        String question
) {
}
