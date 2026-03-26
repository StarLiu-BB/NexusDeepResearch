package com.nexus.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

@Service
@Transactional(readOnly = true)
public class WebSearchService {

    private final RestTemplate restTemplate;
    private final String tavilyApiKey;

    public WebSearchService(
            RestTemplate restTemplate,
            @Value("${TAVILY_API_KEY:}") String tavilyApiKey
    ) {
        this.restTemplate = restTemplate;
        this.tavilyApiKey = tavilyApiKey;
    }

    public String searchWeb(String query, int maxResults) {
        int normalizedMaxResults = maxResults <= 0 ? 3 : maxResults;
        if (tavilyApiKey == null || tavilyApiKey.isBlank()) {
            return """
                    [1] Simulated Tavily Search Result
                    https://example.com/search?q=%s
                    Tavily API key is not configured, returning simulated development data for query: %s
                    
                    """.formatted(query, query);
        }

        ResponseEntity<TavilyResponse> response = restTemplate.postForEntity(
                "https://api.tavily.com/search",
                Map.of(
                        "api_key", tavilyApiKey,
                        "query", query,
                        "max_results", normalizedMaxResults
                ),
                TavilyResponse.class
        );

        TavilyResponse body = response.getBody();
        if (body == null || body.results() == null || body.results().isEmpty()) {
            return "";
        }

        StringBuilder builder = new StringBuilder();
        List<TavilySearchResult> results = body.results();
        for (int index = 0; index < results.size(); index++) {
            TavilySearchResult result = results.get(index);
            builder.append("[")
                    .append(index + 1)
                    .append("] ")
                    .append(result.title() == null ? "" : result.title())
                    .append("\n")
                    .append(result.url() == null ? "" : result.url())
                    .append("\n")
                    .append(result.content() == null ? "" : result.content())
                    .append("\n\n");
        }
        return builder.toString();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TavilyResponse(List<TavilySearchResult> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TavilySearchResult(String title, String url, String content) {
    }
}
