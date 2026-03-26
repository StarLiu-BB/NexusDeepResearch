package com.nexus.agent.tools;

import static org.assertj.core.api.Assertions.assertThat;

import com.nexus.dto.IngestResult;
import com.nexus.dto.SearchResult;
import com.nexus.service.DocumentSearchService;
import com.nexus.service.SseEmitterService;
import com.nexus.service.WebSearchService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

class ResearchToolsTest {

    @Test
    void shouldReturnKnowledgeBaseSearchResults() {
        DocumentSearchService documentSearchService = new DocumentSearchService(new RestTemplate()) {
            @Override
            public List<SearchResult> hybridSearch(String query, String kbId, int topK) {
                return List.of(new SearchResult("AI helps diagnosis", 0.88));
            }

            @Override
            public IngestResult ingestDocument(MultipartFile file, String kbId) {
                return new IngestResult("success", 1);
            }
        };

        WebSearchService webSearchService = new WebSearchService(new RestTemplate(), "") {
            @Override
            public String searchWeb(String query, int maxResults) {
                return "web result";
            }
        };

        ResearchTools researchTools = new ResearchTools(documentSearchService, webSearchService, new SseEmitterService());
        String output = researchTools.searchKnowledgeBase("medical ai", "kb-1");

        assertThat(output).contains("AI helps diagnosis");
        assertThat(output).contains("0.8800");
    }
}
