# FastAPI Service Patterns

## 1. App Layout
- Keep request routing, schemas, compute services, and storage clients separated.
- A small service can stay in `main.py`, but move model loading and retrieval logic into dedicated modules once complexity grows.

## 2. Model Lifecycle
- Load embedding and reranker models once during startup and reuse them.
- Store model handles in `app.state` or a dedicated singleton service object.
- Avoid reloading models per request.

## 3. Async Endpoint Guidance
- Hugging Face inference and local file parsing are blocking work.
- If the endpoint is `async`, push blocking work through a thread pool or a helper that keeps the event loop free.
- If the whole handler is compute-heavy and simple, a synchronous route can be cleaner than a fake-async route.

## 4. Response Envelope
Use a stable envelope:

```json
{"status": "success", "data": {...}}
```

or:

```json
{"status": "error", "message": "reason"}
```

## 5. Data Path Checklist
- Preserve `kb_id`, `doc_id`, `file_hash`, `page`, and `chunk_index`.
- Keep embedding batches at 32 or below.
- Write BM25 indexes to `bm25_indexes/{kb_id}.pkl`.
- Log parse time, embedding time, rerank time, and result sizes.

## 6. Boundary Rules
- Do not implement task orchestration or SSE in Python.
- Do not replace local BGE models with remote embeddings.
- Use direct SDKs if they are simpler than adding LangChain abstractions for a given path.
