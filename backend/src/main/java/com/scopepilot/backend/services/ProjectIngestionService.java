package com.scopepilot.backend.services;

import com.scopepilot.backend.domain.dto.AgreementClarificationResponse;
import com.scopepilot.backend.domain.dto.AgreementIngestionRequest;
import com.scopepilot.backend.domain.dto.AgreementIngestionResponse;
import com.scopepilot.backend.domain.dto.AgreementItemCreateRequest;
import com.scopepilot.backend.domain.dto.AgreementItemResolutionRequest;
import com.scopepilot.backend.domain.dto.AgreementItemResponse;
import com.scopepilot.backend.domain.dto.AgreementItemUpdateRequest;
import com.scopepilot.backend.domain.dto.ChatImportRequest;
import com.scopepilot.backend.domain.dto.ChatImportResponse;
import com.scopepilot.backend.domain.dto.EffortCatalogItemRequest;
import com.scopepilot.backend.domain.dto.EffortCatalogItemResponse;
import com.scopepilot.backend.domain.dto.MessageResponse;
import com.scopepilot.backend.domain.dto.PaymentMilestoneResponse;
import com.scopepilot.backend.domain.dto.PaymentMilestoneStatusRequest;
import com.scopepilot.backend.domain.dto.ProjectCreateRequest;
import com.scopepilot.backend.domain.dto.ProjectResponse;
import com.scopepilot.backend.domain.dto.ReminderResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ProjectIngestionService {

    List<ProjectResponse> listProjects();

    ProjectResponse getProject(Long projectId);

    ProjectResponse createProject(ProjectCreateRequest request);

    AgreementIngestionResponse ingestAgreement(Long projectId, AgreementIngestionRequest request);

    AgreementIngestionResponse ingestAgreementPdf(Long projectId, MultipartFile file);

    List<AgreementItemResponse> getAgreementItems(Long projectId);

    AgreementItemResponse createAgreementItem(Long projectId, AgreementItemCreateRequest request);

    AgreementItemResponse updateAgreementItem(Long projectId, Long itemId, AgreementItemUpdateRequest request);

    List<AgreementClarificationResponse> getAgreementClarifications(Long projectId);

    AgreementItemResponse resolveAgreementClarification(
            Long projectId, Long itemId, AgreementItemResolutionRequest request);

    List<PaymentMilestoneResponse> getProjectMilestones(Long projectId);

    PaymentMilestoneResponse updateMilestoneStatus(
            Long projectId, Long milestoneId, PaymentMilestoneStatusRequest request);

    ChatImportResponse importChat(Long projectId, ChatImportRequest request);

    List<MessageResponse> getProjectMessages(Long projectId);

    List<ReminderResponse> getProjectReminders(Long projectId);

    List<EffortCatalogItemResponse> getEffortCatalog(Long projectId);

    EffortCatalogItemResponse createEffortCatalogItem(Long projectId, EffortCatalogItemRequest request);

    EffortCatalogItemResponse updateEffortCatalogItem(
            Long projectId, Long itemId, EffortCatalogItemRequest request);

    void deleteEffortCatalogItem(Long projectId, Long itemId);

    void deleteProject(Long projectId);
}
