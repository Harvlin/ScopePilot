package com.scopepilot.backend.controllers;

import com.scopepilot.backend.domain.dto.EffortCatalogItemRequest;
import com.scopepilot.backend.domain.dto.EffortCatalogItemResponse;
import com.scopepilot.backend.domain.dto.ProjectCreateRequest;
import com.scopepilot.backend.domain.dto.ProjectResponse;
import com.scopepilot.backend.services.PhaseTwoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final PhaseTwoService phaseTwoService;

    @GetMapping
    public List<ProjectResponse> listProjects() {
        return phaseTwoService.listProjects();
    }

    @GetMapping("/{id}")
    public ProjectResponse getProject(@PathVariable Long id) {
        return phaseTwoService.getProject(id);
    }

    @PostMapping
    public ResponseEntity<ProjectResponse> createProject(@Valid @RequestBody ProjectCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(phaseTwoService.createProject(request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteProject(@PathVariable Long id) {
        phaseTwoService.deleteProject(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{projectId}/effort-catalog")
    public List<EffortCatalogItemResponse> getEffortCatalog(@PathVariable Long projectId) {
        return phaseTwoService.getEffortCatalog(projectId);
    }

    @PostMapping("/{projectId}/effort-catalog")
    public ResponseEntity<EffortCatalogItemResponse> createEffortCatalogItem(
            @PathVariable Long projectId,
            @Valid @RequestBody EffortCatalogItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(phaseTwoService.createEffortCatalogItem(projectId, request));
    }

    @PutMapping("/{projectId}/effort-catalog/{itemId}")
    public EffortCatalogItemResponse updateEffortCatalogItem(
            @PathVariable Long projectId,
            @PathVariable Long itemId,
            @Valid @RequestBody EffortCatalogItemRequest request) {
        return phaseTwoService.updateEffortCatalogItem(projectId, itemId, request);
    }

    @DeleteMapping("/{projectId}/effort-catalog/{itemId}")
    public ResponseEntity<Void> deleteEffortCatalogItem(
            @PathVariable Long projectId,
            @PathVariable Long itemId) {
        phaseTwoService.deleteEffortCatalogItem(projectId, itemId);
        return ResponseEntity.noContent().build();
    }
}
