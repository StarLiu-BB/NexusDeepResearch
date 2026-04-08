package com.nexus.dto;

public record ReportCitationResponse(
        String citationId,
        String sectionName,
        String claimText,
        String sourceType,
        String sourceTitle,
        String fileName,
        Integer pageNumber,
        String sourceUrl,
        String snippet,
        Double confidence
) {
}
