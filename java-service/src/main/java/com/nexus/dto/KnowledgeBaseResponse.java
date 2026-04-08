package com.nexus.dto;

import java.time.LocalDateTime;

public record KnowledgeBaseResponse(String kbId, String name, LocalDateTime createdAt) {
}
