---
name: fastapi-langchain
description: "Use when implementing or reviewing Python FastAPI code for Nexus DeepResearch, especially async endpoints, model lifecycle, BGE-M3 embeddings, reranker loading, Milvus integration, and standard JSON responses."
---

# FastAPI + LangChain

## Overview
Use this skill for the Python microservice side of Nexus DeepResearch. It keeps FastAPI endpoints, local model loading, Milvus calls, and response contracts aligned with the project's RAG boundaries.

## Use This Skill When
- Adding or refactoring Python service endpoints, schemas, or request handlers.
- Loading or reusing BGE-M3 embedding and reranker models.
- Wiring Milvus access or BM25 index operations from FastAPI endpoints.
- Reviewing exception handling, async behavior, or response-envelope consistency.

## Core Workflow
1. Keep the Python service focused on AI computation, parsing, retrieval, and indexing only.
2. Load heavyweight models once and reuse them through app state or dedicated service objects.
3. Preserve document metadata through parsing, chunking, embedding, and retrieval.
4. Return the standard JSON envelope for every endpoint.
5. If the endpoint is `async`, keep blocking inference off the event loop.

## Guardrails
- Do not move Java-side task orchestration or task-state logic into Python.
- Embedding stays on local `BAAI/bge-m3`.
- Reranking stays on `BAAI/bge-reranker-v2-m3`.
- Batch embedding work must stay at 32 chunks or fewer per batch.
- BM25 indexes live at `bm25_indexes/{kb_id}.pkl`.
- If LangChain adds no value for a specific Python path, direct SDK usage is acceptable.

## References
- Read `references/fastapi-service-patterns.md` for startup lifecycle, response envelopes, and async-model guidance.
