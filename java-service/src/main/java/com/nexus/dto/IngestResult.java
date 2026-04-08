package com.nexus.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record IngestResult(
        String status,
        @JsonProperty("doc_id") String docId,
        @JsonProperty("chunks_count") int chunksCount,
        @JsonProperty("page_count") Integer pageCount,
        @JsonProperty("index_version") Long indexVersion,
        @JsonProperty("processing_time_ms") Long processingTimeMs,
        String message
) {
}
