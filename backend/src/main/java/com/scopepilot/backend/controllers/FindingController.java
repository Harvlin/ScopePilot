package com.scopepilot.backend.controllers;

import com.scopepilot.backend.domain.dto.FindingCreateRequest;
import com.scopepilot.backend.domain.dto.FindingResponse;
import com.scopepilot.backend.domain.dto.FindingSubmissionResponse;
import com.scopepilot.backend.domain.dto.HiddenBillResponse;
import com.scopepilot.backend.services.FindingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/projects/{projectId}")
@RequiredArgsConstructor
public class FindingController {

    private final FindingService findingService;

    @PostMapping("/findings")
    public ResponseEntity<FindingSubmissionResponse> createFinding(
            @PathVariable Long projectId, @Valid @RequestBody FindingCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(findingService.createFinding(projectId, request));
    }

    @GetMapping("/findings")
    public List<FindingResponse> getFindings(@PathVariable Long projectId) {
        return findingService.getProjectFindings(projectId);
    }

    @GetMapping("/hidden-bill")
    public HiddenBillResponse getHiddenBill(@PathVariable Long projectId) {
        return findingService.getHiddenBill(projectId);
    }
}
