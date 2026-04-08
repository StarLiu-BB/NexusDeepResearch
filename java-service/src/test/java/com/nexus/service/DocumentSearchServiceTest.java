package com.nexus.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.nexus.dto.IngestResult;
import com.nexus.dto.SearchResult;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

class DocumentSearchServiceTest {

    @Test
    void shouldCallHybridSearchWithExpectedPayload() {
        RestTemplate restTemplate = new RestTemplateBuilder()
                .rootUri("http://python-service")
                .build();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        DocumentSearchService documentSearchService = new DocumentSearchService(restTemplate);

        server.expect(requestTo("http://python-service/api/search/hybrid"))
                .andExpect(method(POST))
                .andExpect(content().json("""
                        {
                          "query": "ai medical",
                          "knowledge_base_id": "kb-1",
                          "top_k": 3
                        }
                        """))
                .andRespond(withSuccess("""
                        {
                          "results": [
                            {
                              "text": "knowledge text",
                              "score": 0.91,
                              "chunk_id": "chunk-1",
                              "doc_id": "doc-1"
                            }
                          ],
                          "hyde_answer": "hyde"
                        }
                        """, MediaType.APPLICATION_JSON));

        List<SearchResult> results = documentSearchService.hybridSearch("ai medical", "kb-1", 3);

        server.verify();
        assertThat(results).hasSize(1);
        assertThat(results.get(0).text()).isEqualTo("knowledge text");
        assertThat(results.get(0).score()).isEqualTo(0.91d);
    }

    @Test
    void shouldCallIngestDocumentWithMultipartPayload() {
        RestTemplate restTemplate = new RestTemplateBuilder()
                .rootUri("http://python-service")
                .build();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        DocumentSearchService documentSearchService = new DocumentSearchService(restTemplate);

        server.expect(requestTo("http://python-service/api/documents/ingest"))
                .andExpect(method(POST))
                .andExpect(content().string(containsString("name=\"knowledge_base_id\"")))
                .andExpect(content().string(containsString("kb-2")))
                .andExpect(content().string(containsString("name=\"doc_id\"")))
                .andExpect(content().string(containsString("doc-9")))
                .andExpect(content().string(containsString("report.pdf")))
                .andRespond(withSuccess("""
                        {
                          "status": "success",
                          "doc_id": "doc-9",
                          "chunks_count": 4,
                          "page_count": 2,
                          "index_version": 11,
                          "processing_time_ms": 120
                        }
                        """, MediaType.APPLICATION_JSON));

        IngestResult result = documentSearchService.ingestDocument(
                "kb-2",
                "doc-9",
                "hash-9",
                "report.pdf",
                "application/pdf",
                "fake-pdf".getBytes(StandardCharsets.UTF_8)
        );

        server.verify();
        assertThat(result.status()).isEqualTo("success");
        assertThat(result.docId()).isEqualTo("doc-9");
        assertThat(result.chunksCount()).isEqualTo(4);
    }
}
