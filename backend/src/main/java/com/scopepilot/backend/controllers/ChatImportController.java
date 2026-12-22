package com.scopepilot.backend.controllers;

import com.scopepilot.backend.domain.dto.ChatImportRequest;
import com.scopepilot.backend.domain.dto.ChatImportResponse;
import com.scopepilot.backend.services.PhaseTwoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/chat")
@RequiredArgsConstructor
public class ChatImportController {

    private final PhaseTwoService phaseTwoService;

    @PostMapping("/import")
    public ChatImportResponse importChat(
            @PathVariable Long projectId, @Valid @RequestBody ChatImportRequest request) {
        return phaseTwoService.importChat(projectId, request);
    }
}
