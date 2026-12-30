package com.scopepilot.backend.controllers;

import com.scopepilot.backend.domain.dto.AgreementClarificationResponse;
import com.scopepilot.backend.domain.dto.AgreementIngestionRequest;
import com.scopepilot.backend.domain.dto.AgreementIngestionResponse;
import com.scopepilot.backend.domain.dto.AgreementItemCreateRequest;
import com.scopepilot.backend.domain.dto.AgreementItemResolutionRequest;
import com.scopepilot.backend.domain.dto.AgreementItemResponse;
import com.scopepilot.backend.domain.dto.AgreementItemUpdateRequest;
import com.scopepilot.backend.domain.dto.PaymentMilestoneResponse;
import com.scopepilot.backend.domain.dto.PaymentMilestoneStatusRequest;
import com.scopepilot.backend.domain.dto.ReminderResponse;
import com.scopepilot.backend.services.ProjectIngestionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/projects/{projectId}")
@RequiredArgsConstructor
public class AgreementController {

    private final ProjectIngestionService projectIngestionService;

    @PostMapping("/agreements/ingest")
    public ResponseEntity<AgreementIngestionResponse> ingestAgreement(
            @PathVariable Long projectId, @Valid @RequestBody AgreementIngestionRequest request) {
        return ResponseEntity.accepted().body(projectIngestionService.ingestAgreement(projectId, request));
    }

    @PostMapping(value = "/agreements/ingest-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<AgreementIngestionResponse> ingestAgreementPdf(
            @PathVariable Long projectId, @RequestPart("file") MultipartFile file) {
        return ResponseEntity.accepted().body(projectIngestionService.ingestAgreementPdf(projectId, file));
    }

    @GetMapping("/agreement-items")
    public List<AgreementItemResponse> getAgreementItems(@PathVariable Long projectId) {
        return projectIngestionService.getAgreementItems(projectId);
    }

    @PostMapping("/agreement-items")
    public ResponseEntity<AgreementItemResponse> createAgreementItem(
            @PathVariable Long projectId,
            @Valid @RequestBody AgreementItemCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(projectIngestionService.createAgreementItem(projectId, request));
    }

    @PutMapping("/agreement-items/{itemId}")
    public AgreementItemResponse updateAgreementItem(
            @PathVariable Long projectId,
            @PathVariable Long itemId,
            @Valid @RequestBody AgreementItemUpdateRequest request) {
        return projectIngestionService.updateAgreementItem(projectId, itemId, request);
    }

    @GetMapping("/agreement-items/clarifications")
    public List<AgreementClarificationResponse> getClarifications(@PathVariable Long projectId) {
        return projectIngestionService.getAgreementClarifications(projectId);
    }

    @PostMapping("/agreement-items/{itemId}/resolve")
    public AgreementItemResponse resolveClarification(
            @PathVariable Long projectId,
            @PathVariable Long itemId,
            @Valid @RequestBody AgreementItemResolutionRequest request) {
        return projectIngestionService.resolveAgreementClarification(projectId, itemId, request);
    }

    @GetMapping("/milestones")
    public List<PaymentMilestoneResponse> getMilestones(@PathVariable Long projectId) {
        return projectIngestionService.getProjectMilestones(projectId);
    }

    @PatchMapping("/milestones/{milestoneId}/status")
    public PaymentMilestoneResponse updateMilestoneStatus(
            @PathVariable Long projectId,
            @PathVariable Long milestoneId,
            @Valid @RequestBody PaymentMilestoneStatusRequest request) {
        return projectIngestionService.updateMilestoneStatus(projectId, milestoneId, request);
    }

    @GetMapping("/reminders")
    public List<ReminderResponse> getReminders(@PathVariable Long projectId) {
        return projectIngestionService.getProjectReminders(projectId);
    }
}
