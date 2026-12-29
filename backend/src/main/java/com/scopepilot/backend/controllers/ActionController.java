package com.scopepilot.backend.controllers;

import com.scopepilot.backend.domain.dto.ActionApprovalResponse;
import com.scopepilot.backend.domain.dto.ActionCreateRequest;
import com.scopepilot.backend.domain.dto.ActionDraftUpdateRequest;
import com.scopepilot.backend.domain.dto.ActionExecuteRequest;
import com.scopepilot.backend.domain.dto.ActionExecutionResponse;
import com.scopepilot.backend.domain.dto.ActionResponse;
import com.scopepilot.backend.domain.dto.StrategySelectionRequest;
import com.scopepilot.backend.services.ActionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class ActionController {

    private final ActionService actionService;

    @PostMapping("/api/v1/projects/{projectId}/findings/{findingId}/strategy")
    public ResponseEntity<List<ActionResponse>> selectStrategy(
            @PathVariable Long projectId,
            @PathVariable Long findingId,
            @Valid @RequestBody StrategySelectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(actionService.selectStrategy(projectId, findingId, request));
    }

    @PostMapping("/api/v1/findings/{findingId}/resolve")
    public ResponseEntity<List<ActionResponse>> resolveFinding(
            @PathVariable Long findingId,
            @Valid @RequestBody StrategySelectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(actionService.resolveFinding(findingId, request));
    }

    @PostMapping("/api/v1/projects/{projectId}/findings/{findingId}/actions")
    public ResponseEntity<ActionResponse> createAction(
            @PathVariable Long projectId,
            @PathVariable Long findingId,
            @Valid @RequestBody ActionCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(actionService.createAction(projectId, findingId, request));
    }

    @GetMapping("/api/v1/projects/{projectId}/actions")
    public List<ActionResponse> getProjectActions(@PathVariable Long projectId) {
        return actionService.getProjectActions(projectId);
    }

    @GetMapping("/api/v1/actions/{actionId}")
    public ActionResponse getAction(@PathVariable Long actionId) {
        return actionService.getAction(actionId);
    }

    @PutMapping("/api/v1/actions/{actionId}")
    public ActionResponse updateDraft(
            @PathVariable Long actionId,
            @Valid @RequestBody ActionDraftUpdateRequest request) {
        return actionService.updateDraft(actionId, request);
    }

    @PostMapping("/api/v1/actions/{actionId}/approve")
    public ActionApprovalResponse approveAction(@PathVariable Long actionId) {
        return actionService.approveAction(actionId);
    }

    @PostMapping("/api/v1/actions/{actionId}/reject")
    public ActionResponse rejectAction(@PathVariable Long actionId) {
        return actionService.rejectAction(actionId);
    }

    @PostMapping("/api/v1/actions/{actionId}/execute")
    public ActionExecutionResponse executeAction(
            @PathVariable Long actionId,
            @RequestBody(required = false) @Valid ActionExecuteRequest request) {
        return actionService.executeAction(actionId, request);
    }

    @GetMapping(value = "/api/v1/actions/{actionId}/change-order.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadChangeOrderPdf(@PathVariable Long actionId) {
        byte[] pdf = actionService.renderChangeOrderPdf(actionId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"change-order-" + actionId + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
