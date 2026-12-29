package com.scopepilot.backend.domain.dto;

import java.util.List;

public record DemoSeedResponse(
        boolean created,
        ProjectResponse project,
        List<RateCardItemResponse> rateCard,
        List<AgreementItemResponse> agreementItems,
        List<PaymentMilestoneResponse> paymentMilestones,
        String disclaimer
) {
}
