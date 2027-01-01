package com.scopepilot.backend.services;

import com.scopepilot.backend.config.WorkspaceKeyResolver;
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

    default List<ProjectResponse> listProjects() {
        return listProjects(WorkspaceKeyResolver.DEFAULT_OWNER_KEY);
    }

    List<ProjectResponse> listProjects(String ownerKey);

    default ProjectResponse getProject(Long projectId) {
        return getProject(projectId, WorkspaceKeyResolver.DEFAULT_OWNER_KEY);
    }

    ProjectResponse getProject(Long projectId, String ownerKey);

    default ProjectResponse createProject(ProjectCreateRequest request) {
        return createProject(request, WorkspaceKeyResolver.DEFAULT_OWNER_KEY);
    }

    ProjectResponse createProject(ProjectCreateRequest request, String ownerKey);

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

    default void deleteProject(Long projectId) {
        deleteProject(projectId, WorkspaceKeyResolver.DEFAULT_OWNER_KEY);
    }

    void deleteProject(Long projectId, String ownerKey);
}
