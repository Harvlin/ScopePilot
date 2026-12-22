package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.AgreementItemType;
import com.scopepilot.backend.domain.enums.ConfirmationStatus;

public record AgreementItemResponse(
        Long id,
        Long projectId,
        AgreementItemType type,
        String value,
        String sourceQuote,
        Integer page,
        ConfirmationStatus confirmationStatus,
        Integer revisionsUsed
) {
}
