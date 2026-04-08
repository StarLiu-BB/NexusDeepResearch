package com.nexus.dto;

import java.time.LocalDateTime;

public record CreateResearchTaskResponse(
        String taskId,
        String status,
        String phase,
        int progress,
        LocalDateTime createdAt,
        String streamUrl,
        String traceId
) {
}
