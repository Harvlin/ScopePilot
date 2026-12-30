package com.scopepilot.backend.controllers;

import com.scopepilot.backend.domain.dto.ChatImportRequest;
import com.scopepilot.backend.domain.dto.ChatImportResponse;
import com.scopepilot.backend.domain.dto.MessageResponse;
import com.scopepilot.backend.services.ProjectIngestionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
public class ChatImportController {

    private final ProjectIngestionService projectIngestionService;

    @PostMapping("/chat/import")
    public ChatImportResponse importChat(
            @PathVariable Long projectId, @Valid @RequestBody ChatImportRequest request) {
        return projectIngestionService.importChat(projectId, request);
    }

    @GetMapping("/messages")
    public List<MessageResponse> getMessages(@PathVariable Long projectId) {
        return projectIngestionService.getProjectMessages(projectId);
    }
}
