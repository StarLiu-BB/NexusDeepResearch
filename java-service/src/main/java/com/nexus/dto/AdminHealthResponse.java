package com.nexus.dto;

public record AdminHealthResponse(
        String status,
        String javaService,
        String pythonService,
        String mysql,
        String redis,
        String milvus,
        int activeEmitters,
        int queuedTasks
) {
}
