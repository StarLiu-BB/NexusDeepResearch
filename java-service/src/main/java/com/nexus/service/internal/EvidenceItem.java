package com.nexus.service.internal;

public record EvidenceItem(
        String claimText,
        String sourceType,
        String sourceTitle,
        String fileName,
        Integer pageNumber,
        String sourceUrl,
        String snippet,
        Double confidence,
        String chunkId,
        String docId,
        String query
) {
}
