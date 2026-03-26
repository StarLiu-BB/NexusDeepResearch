package com.nexus.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record IngestResult(
        String status,
        @JsonProperty("chunks_count") int chunksCount
) {
}
