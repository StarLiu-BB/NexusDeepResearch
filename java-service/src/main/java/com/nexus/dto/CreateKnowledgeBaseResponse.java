package com.nexus.dto;

import java.time.LocalDateTime;

public record CreateKnowledgeBaseResponse(String kbId, String name, LocalDateTime createdAt) {
}
