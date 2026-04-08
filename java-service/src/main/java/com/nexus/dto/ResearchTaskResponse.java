package com.nexus.dto;

import java.time.LocalDateTime;

public record ResearchTaskResponse(
        String taskId,
        String topic,
        String kbId,
        String userId,
        String status,
        String phase,
        int progress,
        String traceId,
        String errorCode,
        String errorMessage,
        String reportId,
        String report,
        int retryCount,
        boolean cancelRequested,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime startedAt,
        LocalDateTime completedAt
) {
}
