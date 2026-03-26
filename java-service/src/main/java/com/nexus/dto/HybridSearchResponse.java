package com.nexus.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record HybridSearchResponse(
        List<SearchResult> results,
        @JsonProperty("hyde_answer") String hydeAnswer
) {
}
