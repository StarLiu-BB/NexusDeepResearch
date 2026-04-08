package com.nexus.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SearchResult(
        String text,
        double score,
        @JsonProperty("chunk_id") String chunkId,
        @JsonProperty("doc_id") String docId,
        @JsonProperty("file_name") String fileName,
        Integer page,
        @JsonProperty("chunk_index") Integer chunkIndex,
        @JsonProperty("file_hash") String fileHash,
        @JsonProperty("source_type") String sourceType,
        @JsonProperty("source_url") String sourceUrl,
        @JsonProperty("vector_score") Double vectorScore,
        @JsonProperty("bm25_rank") Integer bm25Rank,
        @JsonProperty("rrf_score") Double rrfScore,
        @JsonProperty("rerank_score") Double rerankScore
) {
}
