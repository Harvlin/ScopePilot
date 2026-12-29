package com.scopepilot.backend.controllers;

import com.scopepilot.backend.domain.dto.DemoResetResponse;
import com.scopepilot.backend.domain.dto.DemoSeedResponse;
import com.scopepilot.backend.services.DemoSeedService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/demo")
@RequiredArgsConstructor
public class DemoController {

    private final DemoSeedService demoSeedService;

    @PostMapping("/seed")
    public ResponseEntity<DemoSeedResponse> seed() {
        DemoSeedResponse response = demoSeedService.seedCoffeeShopDemo();
        HttpStatus status = response.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }

    @PostMapping("/reset")
    public DemoResetResponse reset() {
        return demoSeedService.resetAllDemos();
    }
}
