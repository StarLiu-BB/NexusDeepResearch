package com.nexus.dto;

import java.time.LocalDateTime;

public record ResearchTaskResponse(
        String taskId,
        String topic,
        String kbId,
        String userId,
        String status,
        String report,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
