package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.ChatDateOrder;
import com.scopepilot.backend.domain.enums.ChatExportFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChatImportRequest(
        @NotNull ChatExportFormat format,
        @NotBlank @Size(max = 255) String freelancerName,
        @NotBlank @Size(max = 2000000) String text,
        @Size(max = 255) String sourceId,
        ChatDateOrder dateOrder
) {
}
