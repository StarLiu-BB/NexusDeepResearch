package com.nexus.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.nexus.service.internal.WebSearchItem;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

@Service
@Transactional(readOnly = true)
public class WebSearchService {

    private final RestTemplate restTemplate;
    private final String tavilyApiKey;

    public WebSearchService(RestTemplate restTemplate, @Value("${TAVILY_API_KEY:}") String tavilyApiKey) {
        this.restTemplate = restTemplate;
        this.tavilyApiKey = tavilyApiKey;
    }

    public List<WebSearchItem> search(String query, int maxResults) {
        int limit = maxResults <= 0 ? 4 : Math.min(maxResults, 8);
        if (!StringUtils.hasText(tavilyApiKey)) {
            return List.of(new WebSearchItem(
                    "Simulated Web Result",
                    "https://example.com/search?q=" + query.replace(' ', '+'),
                    "Tavily API key is not configured, returning development placeholder content for query: " + query,
                    0.35d
            ));
        }

        ResponseEntity<TavilyResponse> response = restTemplate.postForEntity(
                "https://api.tavily.com/search",
                Map.of(
                        "api_key", tavilyApiKey,
                        "query", query,
                        "max_results", limit
                ),
                TavilyResponse.class
        );
        TavilyResponse body = response.getBody();
        if (body == null || body.results() == null) {
            return List.of();
        }

        Map<String, WebSearchItem> deduplicated = new LinkedHashMap<>();
        for (TavilyResult item : body.results()) {
            if (item == null || !StringUtils.hasText(item.url())) {
                continue;
            }
            deduplicated.putIfAbsent(item.url(), new WebSearchItem(
                    item.title() == null ? item.url() : item.title(),
                    item.url(),
                    item.content() == null ? "" : item.content(),
                    scoreSource(item.url())
            ));
        }
        return new ArrayList<>(deduplicated.values());
    }

    private double scoreSource(String url) {
        try {
            String host = URI.create(url).getHost();
            if (!StringUtils.hasText(host)) {
                return 0.5d;
            }
            String normalized = host.toLowerCase(Locale.ROOT);
            if (normalized.endsWith(".gov") || normalized.endsWith(".edu")) {
                return 0.95d;
            }
            if (normalized.contains("wikipedia") || normalized.contains("github")) {
                return 0.72d;
            }
            return normalized.startsWith("www.") ? 0.68d : 0.62d;
        } catch (Exception exception) {
            return 0.5d;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TavilyResponse(List<TavilyResult> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TavilyResult(String title, String url, String content) {
    }
}
