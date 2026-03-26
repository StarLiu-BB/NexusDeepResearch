# Schema and Query

## 1. Collection Strategy
- Default to one chunk-oriented collection with scalar filters such as `kb_id` unless there is a strong lifecycle reason to split collections.
- Avoid creating many tiny collections unless deletion and isolation requirements clearly justify it.

## 2. Suggested Fields
- `chunk_id`: stable primary key, ideally deterministic.
- `kb_id`: knowledge-base scope.
- `doc_id`: source document identifier.
- `file_hash`: duplicate-detection and cleanup helper.
- `page`: source page number.
- `chunk_index`: order within the document.
- `content`: chunk text for direct retrieval payloads.
- `embedding`: float vector field.

For `BAAI/bge-m3`, the embedding dimension is typically 1024. Confirm against the actual model output before creating the collection.

## 3. Index and Search Defaults
- Metric: `COSINE`
- Index: `HNSW`
- Reasonable starting params: `M=32`, `efConstruction=200`
- Reasonable starting search param: `ef=64`

Treat these as starting points, not untouchable constants. Tune with recall and latency measurements.

## 4. Write Path Rules
- Build deterministic chunk IDs like `kb:doc:page:chunk`.
- Skip or upsert duplicate chunks when `file_hash` already exists for the same source.
- Insert scalar metadata together with vectors so downstream filtering stays cheap.

## 5. Query Path Rules
- Search by semantic vector first with metadata filters for the current `kb_id`.
- Return enough candidates for hybrid fusion, not just the final visible top results.
- Do not treat Milvus scores as final ranking when BM25, RRF, and reranking still need to run.
