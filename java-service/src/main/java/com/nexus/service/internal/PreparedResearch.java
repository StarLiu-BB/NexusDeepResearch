package com.nexus.service.internal;

import java.util.List;

public record PreparedResearch(
        List<String> subQuestions,
        List<EvidenceItem> evidenceItems,
        String evidenceSummary,
        String analysis,
        String sourcesDigest
) {
}
