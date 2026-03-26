---
name: milvus-vector-db
description: "Use when creating or reviewing Milvus collections, HNSW plus COSINE index settings, vector insert and search code, or chunk metadata design for Nexus DeepResearch retrieval flows."
---

# Milvus Vector DB

## Overview
Use this skill for chunk storage, vector indexing, and semantic retrieval design in Milvus. It keeps the vector layer aligned with the project's hybrid retrieval, RRF, and rerank pipeline.

## Use This Skill When
- Designing or changing Milvus collection schema.
- Creating HNSW indexes or tuning search parameters.
- Implementing insert, upsert, delete, or search paths for chunk vectors.
- Deciding how Milvus results feed the hybrid retrieval pipeline.

## Core Workflow
1. Model the storage unit as a retrievable chunk with stable metadata.
2. Keep vector retrieval focused on recall and let RRF plus reranking handle final ordering.
3. Filter by scalar metadata such as `kb_id` and `doc_id` before widening top-k unnecessarily.
4. Use deterministic chunk identifiers to simplify idempotent writes and deletion.
5. Tune HNSW for recall and latency after basic correctness is stable.

## Guardrails
- Retrieval metric stays `COSINE`.
- Index family stays HNSW unless there is a strong benchmark-backed reason to change it.
- Milvus search is only one stage in the pipeline; do not skip BM25, RRF, or reranking.
- Preserve enough metadata for traceability back to source pages and file hashes.
- Pair this skill with `$fastapi-langchain` when the Milvus path is exposed through the Python microservice.

## References
- Read `references/schema-and-query.md` for collection strategy, schema fields, and query defaults.
