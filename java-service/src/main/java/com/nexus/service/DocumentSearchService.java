package com.nexus.service;

import com.nexus.dto.HybridSearchResponse;
import com.nexus.dto.IngestResult;
import com.nexus.dto.SearchResult;
import java.io.IOException;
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
import org.springframework.util.StringUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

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
            log.info("Skipping hybrid search because kbId is blank");
            return List.of();
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> requestBody = Map.of(
                "query", query,
                "knowledge_base_id", kbId,
                "top_k", topK
        );

        ResponseEntity<HybridSearchResponse> response = restTemplate.postForEntity(
                "/api/search/hybrid",
                new HttpEntity<>(requestBody, headers),
                HybridSearchResponse.class
        );

        HybridSearchResponse responseBody = response.getBody();
        List<SearchResult> results = responseBody == null || responseBody.results() == null
                ? List.of()
                : responseBody.results();

        log.info("Hybrid search returned {} results for kbId={}", results.size(), kbId);
        return results;
    }

    public IngestResult ingestDocument(MultipartFile file, String kbId) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);

            MultiValueMap<String, Object> requestBody = new LinkedMultiValueMap<>();
            requestBody.add("knowledge_base_id", kbId);
            requestBody.add("file", buildFilePart(file));

            ResponseEntity<IngestResult> response = restTemplate.postForEntity(
                    "/api/documents/ingest",
                    new HttpEntity<>(requestBody, headers),
                    IngestResult.class
            );

            IngestResult result = response.getBody();
            if (result == null) {
                return new IngestResult("error", 0);
            }
            return result;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to read upload bytes", exception);
        }
    }

    private HttpEntity<ByteArrayResource> buildFilePart(MultipartFile file) throws IOException {
        HttpHeaders fileHeaders = new HttpHeaders();
        if (file.getContentType() != null && !file.getContentType().isBlank()) {
            fileHeaders.setContentType(MediaType.parseMediaType(file.getContentType()));
        }

        ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
            @Override
            public String getFilename() {
                return file.getOriginalFilename();
            }
        };

        return new HttpEntity<>(resource, fileHeaders);
    }
}
