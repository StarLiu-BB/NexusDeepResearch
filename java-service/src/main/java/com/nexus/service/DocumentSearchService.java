package com.nexus.service;

import com.nexus.dto.HybridSearchResponse;
import com.nexus.dto.IngestResult;
import com.nexus.dto.SearchResult;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

@Service
@Transactional(readOnly = true)
public class DocumentSearchService {

    private static final Logger log = LoggerFactory.getLogger(DocumentSearchService.class);

    private final RestTemplate restTemplate;

    public DocumentSearchService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public List<SearchResult> hybridSearch(String query, String kbId, int topK) {
        if (!StringUtils.hasText(kbId)) {
            return List.of();
        }
        ResponseEntity<HybridSearchResponse> response = restTemplate.postForEntity(
                "/api/search/hybrid",
                Map.of(
                        "query", query,
                        "knowledge_base_id", kbId,
                        "top_k", Math.max(topK, 1)
                ),
                HybridSearchResponse.class
        );
        HybridSearchResponse body = response.getBody();
        List<SearchResult> results = body == null || body.results() == null ? List.of() : body.results();
        log.info("Hybrid search returned {} results for kbId={}", results.size(), kbId);
        return results;
    }

    public IngestResult ingestDocument(
            String kbId,
            String docId,
            String fileHash,
            String fileName,
            String contentType,
            byte[] content
    ) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("knowledge_base_id", kbId);
        body.add("doc_id", docId);
        body.add("file_hash", fileHash);
        body.add("file_name", fileName);
        body.add("file", new HttpEntity<>(new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return fileName;
            }
        }, fileHeaders(contentType)));

        ResponseEntity<IngestResult> response = restTemplate.postForEntity(
                "/api/documents/ingest",
                new HttpEntity<>(body, headers),
                IngestResult.class
        );
        IngestResult result = response.getBody();
        if (result == null) {
            return new IngestResult("error", docId, 0, 0, null, null, "Python service returned empty body");
        }
        return result;
    }

    public void deleteDocument(String kbId, String docId) {
        restTemplate.delete("/api/collections/{kbId}/documents/{docId}", kbId, docId);
    }

    public void rebuildKnowledgeBase(String kbId) {
        restTemplate.postForEntity("/api/collections/{kbId}/rebuild", null, Map.class, kbId);
    }

    public Map<String, Object> collectionStats(String kbId) {
        ResponseEntity<Map> response = restTemplate.getForEntity("/api/collections/{kbId}/stats", Map.class, kbId);
        return response.getBody() == null ? Map.of() : response.getBody();
    }

    private HttpHeaders fileHeaders(String contentType) {
        HttpHeaders headers = new HttpHeaders();
        if (StringUtils.hasText(contentType)) {
            headers.setContentType(MediaType.parseMediaType(contentType));
        }
        return headers;
    }
}
