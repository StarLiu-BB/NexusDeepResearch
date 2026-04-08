package com.nexus.service.internal;

import java.util.List;

public record WorkflowResult(
        String title,
        String summary,
        String markdown,
        String confidenceNote,
        List<EvidenceItem> evidenceItems
) {
}
