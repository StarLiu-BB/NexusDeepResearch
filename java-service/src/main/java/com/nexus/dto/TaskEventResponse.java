package com.nexus.dto;

import java.time.OffsetDateTime;
import java.util.Map;

public record TaskEventResponse(
        Long eventId,
        String taskId,
        String eventType,
        String status,
        String phase,
        int progress,
        String message,
        String traceId,
        OffsetDateTime timestamp,
        Map<String, Object> data
) {
}
