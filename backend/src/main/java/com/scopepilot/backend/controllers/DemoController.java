package com.scopepilot.backend.controllers;

import com.scopepilot.backend.config.WorkspaceKeyResolver;
import com.scopepilot.backend.domain.dto.DemoResetResponse;
import com.scopepilot.backend.domain.dto.DemoSeedResponse;
import com.scopepilot.backend.services.DemoSeedService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/demo")
@RequiredArgsConstructor
public class DemoController {

    private final DemoSeedService demoSeedService;

    @PostMapping("/seed")
    public ResponseEntity<DemoSeedResponse> seed(
            @RequestHeader(value = WorkspaceKeyResolver.HEADER_NAME, required = false) String workspaceKey) {
        String ownerKey = WorkspaceKeyResolver.resolve(workspaceKey);
        DemoSeedResponse response = demoSeedService.seedCoffeeShopDemo(ownerKey);
        HttpStatus status = response.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }

    @PostMapping("/reset")
    public DemoResetResponse reset(
            @RequestHeader(value = WorkspaceKeyResolver.HEADER_NAME, required = false) String workspaceKey) {
        String ownerKey = WorkspaceKeyResolver.resolve(workspaceKey);
        return demoSeedService.resetAllDemos(ownerKey);
    }
}
