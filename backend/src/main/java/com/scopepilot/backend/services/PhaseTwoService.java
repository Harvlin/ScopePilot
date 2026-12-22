package com.scopepilot.backend.services;

import com.scopepilot.backend.domain.dto.AgreementClarificationResponse;
import com.scopepilot.backend.domain.dto.AgreementIngestionRequest;
import com.scopepilot.backend.domain.dto.AgreementIngestionResponse;
import com.scopepilot.backend.domain.dto.AgreementItemResolutionRequest;
import com.scopepilot.backend.domain.dto.AgreementItemResponse;
import com.scopepilot.backend.domain.dto.AgreementItemUpdateRequest;
import com.scopepilot.backend.domain.dto.ChatImportRequest;
import com.scopepilot.backend.domain.dto.ChatImportResponse;
import com.scopepilot.backend.domain.dto.PaymentMilestoneResponse;
import com.scopepilot.backend.domain.dto.PaymentMilestoneStatusRequest;

import java.util.List;

public interface PhaseTwoService {

    AgreementIngestionResponse ingestAgreement(Long projectId, AgreementIngestionRequest request);

    List<AgreementItemResponse> getAgreementItems(Long projectId);

    AgreementItemResponse updateAgreementItem(Long projectId, Long itemId, AgreementItemUpdateRequest request);

    List<AgreementClarificationResponse> getAgreementClarifications(Long projectId);

    AgreementItemResponse resolveAgreementClarification(
            Long projectId, Long itemId, AgreementItemResolutionRequest request);

    PaymentMilestoneResponse updateMilestoneStatus(
            Long projectId, Long milestoneId, PaymentMilestoneStatusRequest request);

    ChatImportResponse importChat(Long projectId, ChatImportRequest request);

    void deleteProject(Long projectId);
}
