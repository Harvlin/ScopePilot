package com.scopepilot.backend.domain.dto;

import java.util.List;

public record DemoResetResponse(
        List<DemoSeedResponse> projects,
        String disclaimer
) {
}
