package com.nexus.dto;

import java.time.LocalDateTime;

public record KnowledgeDocumentResponse(
        String docId,
        String kbId,
        String filename,
        String status,
        int chunksCount,
        Integer pageCount,
        Long fileSize,
        Long indexVersion,
        String sourceType,
        String sourceUrl,
        String errorMessage,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime lastIndexedAt
) {
}
