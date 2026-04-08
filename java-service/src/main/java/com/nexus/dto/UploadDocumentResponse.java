package com.nexus.dto;

public record UploadDocumentResponse(
        String docId,
        String status,
        int chunksCount,
        boolean duplicate,
        String message,
        Long indexVersion
) {
}
