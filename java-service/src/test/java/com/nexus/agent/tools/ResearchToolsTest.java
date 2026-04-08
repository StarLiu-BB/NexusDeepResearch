package com.nexus.agent.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nexus.dto.SearchResult;
import com.nexus.service.DocumentSearchService;
import com.nexus.service.WebSearchService;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResearchToolsTest {

    @Test
    void shouldReturnKnowledgeBaseSearchResults() {
        DocumentSearchService documentSearchService = mock(DocumentSearchService.class);
        WebSearchService webSearchService = mock(WebSearchService.class);
        when(documentSearchService.hybridSearch("medical ai", "kb-1", 5)).thenReturn(List.of(
                new SearchResult("AI helps diagnosis", 0.88, "chunk-1", "doc-1", "report.pdf", 2, 0, "hash", "knowledge_base", "kb://kb-1/doc-1", 0.76, 1, 0.04, 0.88)
        ));

        ResearchTools researchTools = new ResearchTools(documentSearchService, webSearchService);
        String output = researchTools.searchKnowledgeBase("medical ai", "kb-1");

        assertThat(output).contains("AI helps diagnosis");
        assertThat(output).contains("0.8800");
    }
}
