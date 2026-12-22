package com.scopepilot.backend.domain.dto;

import com.scopepilot.backend.domain.enums.MessageSender;

import java.time.LocalDateTime;

public record MessageResponse(
        Long id,
        Long projectId,
        LocalDateTime sentAt,
        MessageSender sender,
        String content,
        String sourceId,
        String dedupHash
) {
}
