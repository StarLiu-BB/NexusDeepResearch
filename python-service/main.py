import logging
import os
import pickle
import re
import tempfile
import threading
import time
import uuid
from contextlib import asynccontextmanager
from pathlib import Path
from typing import Any

import httpx
from fastapi import FastAPI, File, Form, UploadFile
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

try:
    from langchain_community.document_loaders import PyPDFLoader
except ImportError:  # pragma: no cover - optional in lightweight test envs
    PyPDFLoader = None

try:
    from langchain_huggingface import HuggingFaceEmbeddings
except ImportError:  # pragma: no cover - optional in lightweight test envs
    HuggingFaceEmbeddings = Any

try:
    from langchain_text_splitters import RecursiveCharacterTextSplitter
except ImportError:  # pragma: no cover - optional in lightweight test envs
    RecursiveCharacterTextSplitter = None

try:
    from pymilvus import Collection, CollectionSchema, DataType, FieldSchema, connections, utility
except ImportError:  # pragma: no cover - optional in lightweight test envs
    Collection = Any
    CollectionSchema = None
    DataType = None
    FieldSchema = None
    connections = None
    utility = None

try:
    from rank_bm25 import BM25Okapi
except ImportError:  # pragma: no cover - optional in lightweight test envs
    BM25Okapi = None

MODEL_NAME = os.getenv("EMBEDDING_MODEL_NAME", "BAAI/bge-m3")
RERANKER_MODEL_NAME = os.getenv("RERANKER_MODEL_NAME", "BAAI/bge-reranker-v2-m3")
MILVUS_HOST = os.getenv("APP_MILVUS_HOST", os.getenv("MILVUS_HOST", "localhost"))
MILVUS_PORT = os.getenv("APP_MILVUS_PORT", os.getenv("MILVUS_PORT", "19530"))
MILVUS_ALIAS = "default"
EMBEDDING_DIM = 1024
EMBEDDING_BATCH_SIZE = 32
VECTOR_SEARCH_LIMIT = 10
BM25_SEARCH_LIMIT = 10
RRF_K = 60
BM25_INDEX_DIR = Path(__file__).resolve().parent / "bm25_indexes"
DEFAULT_DASHSCOPE_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1"

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)


class MilvusOperationError(Exception):
    pass


class HybridSearchRequest(BaseModel):
    query: str
    knowledge_base_id: str
    top_k: int = Field(default=5, ge=1, le=20)
    use_hyde: bool = True


def load_embedding_model() -> Any:
    logger.info("Loading embedding model: %s", MODEL_NAME)
    model = HuggingFaceEmbeddings(
        model=MODEL_NAME,
        model_kwargs={"device": "cpu"},
        encode_kwargs={"batch_size": EMBEDDING_BATCH_SIZE, "normalize_embeddings": True},
    )
    logger.info("Embedding model loaded successfully: %s", MODEL_NAME)
    return model


def load_reranker_model():
    from sentence_transformers import CrossEncoder

    logger.info("Loading reranker model: %s", RERANKER_MODEL_NAME)
    model = CrossEncoder(RERANKER_MODEL_NAME, device="cpu")
    logger.info("Reranker model loaded successfully: %s", RERANKER_MODEL_NAME)
    return model


def connect_to_milvus() -> None:
    if connections is None:
        raise MilvusOperationError("pymilvus is not installed")
    try:
        connections.connect(alias=MILVUS_ALIAS, host=MILVUS_HOST, port=MILVUS_PORT)
        logger.info("Connected to Milvus at %s:%s", MILVUS_HOST, MILVUS_PORT)
    except Exception as exc:
        logger.exception("Failed to connect to Milvus")
        raise MilvusOperationError(str(exc)) from exc


def disconnect_from_milvus() -> None:
    if connections is None:
        return
    try:
        connections.disconnect(alias=MILVUS_ALIAS)
    except Exception:
        logger.debug("Milvus disconnect skipped", exc_info=True)


def build_collection_name(knowledge_base_id: str) -> str:
    normalized = re.sub(r"[^a-zA-Z0-9_]", "_", knowledge_base_id).strip("_")
    if not normalized:
        normalized = "default"
    return f"kb_{normalized}"[:255]


def build_bm25_index_path(knowledge_base_id: str) -> Path:
    BM25_INDEX_DIR.mkdir(parents=True, exist_ok=True)
    safe_name = re.sub(r"[^a-zA-Z0-9_-]", "_", knowledge_base_id).strip("_") or "default"
    return BM25_INDEX_DIR / f"{safe_name}.pkl"


def load_pdf_documents(file_path: str) -> list[Any]:
    if PyPDFLoader is None:
        raise RuntimeError("langchain-community is not installed")
    return PyPDFLoader(file_path).load()


def split_documents(documents: list[Any]) -> list[Any]:
    if RecursiveCharacterTextSplitter is None:
        # Lightweight fallback for test environments without LangChain splitters.
        chunks: list[Any] = []
        for document in documents:
            text = getattr(document, "page_content", "") or ""
            metadata = getattr(document, "metadata", {}) or {}
            if len(text) <= 600:
                chunks.append(document)
                continue
            start = 0
            while start < len(text):
                end = min(len(text), start + 600)
                chunk_text = text[start:end]
                chunks.append(type("Chunk", (), {"page_content": chunk_text, "metadata": metadata})())
                start = max(end - 80, start + 1)
        return chunks
    splitter = RecursiveCharacterTextSplitter(
        chunk_size=600,
        chunk_overlap=80,
        separators=["\n\n", "\n", "。", "！", "？", " ", ""],
    )
    return splitter.split_documents(documents)


def tokenize_for_bm25(text: str) -> list[str]:
    lowered = text.lower()
    tokens = re.findall(r"[\u4e00-\u9fff]|[a-z0-9_]+", lowered)
    return tokens or list(lowered)


def embed_texts_in_batches(embedding_model: HuggingFaceEmbeddings, texts: list[str]) -> list[list[float]]:
    vectors: list[list[float]] = []
    for start in range(0, len(texts), EMBEDDING_BATCH_SIZE):
        batch = texts[start : start + EMBEDDING_BATCH_SIZE]
        vectors.extend(embedding_model.embed_documents(batch))
    return vectors


def embed_query_text(embedding_model: HuggingFaceEmbeddings, text: str) -> list[float]:
    if hasattr(embedding_model, "embed_query"):
        return embedding_model.embed_query(text)
    return embedding_model.embed_documents([text])[0]


def load_bm25_index_data(knowledge_base_id: str) -> dict[str, Any] | None:
    if BM25Okapi is None:
        raise RuntimeError("rank-bm25 is not installed")
    index_path = build_bm25_index_path(knowledge_base_id)
    if not index_path.exists():
        return None
    with index_path.open("rb") as file_handle:
        data = pickle.load(file_handle)
    records = data.get("records", [])
    data["records"] = records
    if "bm25" not in data:
        tokenized_texts = [tokenize_for_bm25(record["text"]) for record in records] or [["empty"]]
        data["bm25"] = BM25Okapi(tokenized_texts)
    return data


def save_bm25_records(knowledge_base_id: str, records: list[dict[str, Any]], index_version: int | None = None) -> None:
    if BM25Okapi is None:
        raise RuntimeError("rank-bm25 is not installed")
    tokenized_texts = [tokenize_for_bm25(record["text"]) for record in records] or [["empty"]]
    payload = {
        "bm25": BM25Okapi(tokenized_texts),
        "records": records,
        "index_version": index_version,
    }
    index_path = build_bm25_index_path(knowledge_base_id)
    with index_path.open("wb") as file_handle:
        pickle.dump(payload, file_handle)


def merge_bm25_records(knowledge_base_id: str, new_records: list[dict[str, Any]], index_version: int) -> None:
    existing_data = load_bm25_index_data(knowledge_base_id)
    merged: dict[str, dict[str, Any]] = {}
    if existing_data:
        for record in existing_data.get("records", []):
            merged[record["chunk_id"]] = record
    for record in new_records:
        merged[record["chunk_id"]] = record
    save_bm25_records(knowledge_base_id, list(merged.values()), index_version=index_version)


def remove_bm25_records(knowledge_base_id: str, doc_id: str) -> None:
    existing_data = load_bm25_index_data(knowledge_base_id)
    if not existing_data:
        return
    remaining = [record for record in existing_data.get("records", []) if record.get("doc_id") != doc_id]
    save_bm25_records(knowledge_base_id, remaining, index_version=int(time.time()))


def get_collection(knowledge_base_id: str) -> Any | None:
    if utility is None:
        raise MilvusOperationError("pymilvus is not installed")
    collection_name = build_collection_name(knowledge_base_id)
    try:
        if utility.has_collection(collection_name, using=MILVUS_ALIAS):
            return Collection(name=collection_name, using=MILVUS_ALIAS)
        return None
    except Exception as exc:
        raise MilvusOperationError(f"Failed to access Milvus collection: {exc}") from exc


def ensure_collection(knowledge_base_id: str) -> Any:
    if Collection is Any or CollectionSchema is None or DataType is None or FieldSchema is None:
        raise MilvusOperationError("pymilvus is not installed")
    existing_collection = get_collection(knowledge_base_id)
    if existing_collection is not None:
        return existing_collection

    collection_name = build_collection_name(knowledge_base_id)
    try:
        fields = [
            FieldSchema(name="id", dtype=DataType.VARCHAR, is_primary=True, auto_id=False, max_length=64),
            FieldSchema(name="doc_id", dtype=DataType.VARCHAR, max_length=64),
            FieldSchema(name="chunk_id", dtype=DataType.VARCHAR, max_length=96),
            FieldSchema(name="file_hash", dtype=DataType.VARCHAR, max_length=64),
            FieldSchema(name="file_name", dtype=DataType.VARCHAR, max_length=255),
            FieldSchema(name="source_type", dtype=DataType.VARCHAR, max_length=32),
            FieldSchema(name="source_url", dtype=DataType.VARCHAR, max_length=1024),
            FieldSchema(name="page", dtype=DataType.INT64),
            FieldSchema(name="chunk_index", dtype=DataType.INT64),
            FieldSchema(name="index_version", dtype=DataType.INT64),
            FieldSchema(name="text", dtype=DataType.VARCHAR, max_length=65535),
            FieldSchema(name="embedding", dtype=DataType.FLOAT_VECTOR, dim=EMBEDDING_DIM),
        ]
        schema = CollectionSchema(fields=fields, description=f"Knowledge base {knowledge_base_id}")
        collection = Collection(name=collection_name, schema=schema, using=MILVUS_ALIAS)
        collection.create_index(
            field_name="embedding",
            index_params={
                "index_type": "HNSW",
                "metric_type": "COSINE",
                "params": {"M": 16, "efConstruction": 200},
            },
        )
        return collection
    except Exception as exc:
        raise MilvusOperationError(f"Failed to prepare Milvus collection: {exc}") from exc


def insert_chunks(collection: Any, records: list[dict[str, Any]], embeddings: list[list[float]]) -> None:
    try:
        collection.insert(
            [
                [record["id"] for record in records],
                [record["doc_id"] for record in records],
                [record["chunk_id"] for record in records],
                [record["file_hash"] for record in records],
                [record["file_name"] for record in records],
                [record["source_type"] for record in records],
                [record["source_url"] for record in records],
                [record["page"] for record in records],
                [record["chunk_index"] for record in records],
                [record["index_version"] for record in records],
                [record["text"] for record in records],
                embeddings,
            ]
        )
        collection.flush()
    except Exception as exc:
        raise MilvusOperationError(f"Failed to write vectors to Milvus: {exc}") from exc


def milvus_vector_search(collection: Any | None, query_vector: list[float], limit: int = VECTOR_SEARCH_LIMIT) -> list[dict[str, Any]]:
    if collection is None:
        return []
    try:
        collection.load()
        results = collection.search(
            data=[query_vector],
            anns_field="embedding",
            param={"metric_type": "COSINE", "params": {"nprobe": 16}},
            limit=limit,
            output_fields=["doc_id", "chunk_id", "file_hash", "file_name", "source_type", "source_url", "page", "chunk_index", "index_version", "text"],
        )
    except Exception as exc:
        raise MilvusOperationError(f"Failed to query Milvus: {exc}") from exc

    output: list[dict[str, Any]] = []
    for hit in (results[0] if results else []):
        entity = getattr(hit, "entity", None)
        getter = getattr(entity, "get", None)
        text = getter("text") if callable(getter) else None
        if not text:
            continue
        output.append(
            {
                "id": getter("chunk_id") if callable(getter) else None,
                "doc_id": getter("doc_id") if callable(getter) else None,
                "chunk_id": getter("chunk_id") if callable(getter) else None,
                "file_hash": getter("file_hash") if callable(getter) else None,
                "file_name": getter("file_name") if callable(getter) else None,
                "source_type": getter("source_type") if callable(getter) else "knowledge_base",
                "source_url": getter("source_url") if callable(getter) else None,
                "page": int(getter("page")) if callable(getter) and getter("page") is not None else None,
                "chunk_index": int(getter("chunk_index")) if callable(getter) and getter("chunk_index") is not None else None,
                "index_version": int(getter("index_version")) if callable(getter) and getter("index_version") is not None else None,
                "text": str(text),
                "vector_score": float(getattr(hit, "score", 0.0)),
            }
        )
    return output


def bm25_keyword_search(query: str, knowledge_base_id: str, limit: int = BM25_SEARCH_LIMIT) -> list[dict[str, Any]]:
    index_data = load_bm25_index_data(knowledge_base_id)
    if not index_data:
        return []
    records = index_data.get("records", [])
    if not records:
        return []
    bm25: BM25Okapi = index_data["bm25"]
    query_tokens = tokenize_for_bm25(query)
    scores = bm25.get_scores(query_tokens)
    ranked_indices = sorted(range(len(records)), key=lambda idx: float(scores[idx]), reverse=True)[:limit]
    output = []
    for rank, index in enumerate(ranked_indices, start=1):
        record = dict(records[index])
        record["bm25_rank"] = rank
        record["score"] = float(scores[index])
        output.append(record)
    return output


def rrf_fuse(vector_results: list[dict[str, Any]], bm25_results: list[dict[str, Any]], limit: int = 10) -> list[dict[str, Any]]:
    fused: dict[str, dict[str, Any]] = {}
    scores: dict[str, float] = {}

    for rank, item in enumerate(vector_results, start=1):
        key = item.get("chunk_id") or item.get("id") or str(rank)
        fused[key] = {**item}
        scores[key] = scores.get(key, 0.0) + 1.0 / (RRF_K + rank)

    for rank, item in enumerate(bm25_results, start=1):
        key = item.get("chunk_id") or item.get("id") or str(rank)
        merged = fused.get(key, {})
        fused[key] = {**merged, **item}
        scores[key] = scores.get(key, 0.0) + 1.0 / (RRF_K + rank)

    ranked = sorted(scores.items(), key=lambda pair: pair[1], reverse=True)[:limit]
    output = []
    for key, score in ranked:
        record = fused[key]
        record["rrf_score"] = float(score)
        output.append(record)
    return output


def rerank_results(query: str, candidate_items: list[dict[str, Any]], top_k: int, reranker_model: Any) -> list[dict[str, Any]]:
    if not candidate_items:
        return []
    pairs = [(query, item["text"]) for item in candidate_items]
    scores = reranker_model.predict(pairs)
    reranked = []
    for item, score in zip(candidate_items, scores):
        enriched = dict(item)
        enriched["score"] = float(score)
        enriched["rerank_score"] = float(score)
        reranked.append(enriched)
    reranked.sort(key=lambda item: item["rerank_score"], reverse=True)
    return reranked[:top_k]


def resolve_llm_settings() -> tuple[str | None, str | None, str | None]:
    api_key = os.getenv("DASHSCOPE_API_KEY")
    if not api_key:
        return None, None, None
    base_url = os.getenv("DASHSCOPE_BASE_URL", DEFAULT_DASHSCOPE_BASE_URL)
    model_name = os.getenv("DASHSCOPE_MODEL_NAME", "qwen-plus")
    return api_key, base_url, model_name


async def generate_hyde_answer(query: str) -> str:
    api_key, base_url, model_name = resolve_llm_settings()
    if not api_key or not base_url or not model_name:
        return query
    try:
        async with httpx.AsyncClient(timeout=30.0) as client:
            response = await client.post(
                f"{base_url.rstrip('/')}/chat/completions",
                headers={"Authorization": f"Bearer {api_key}"},
                json={
                    "model": model_name,
                    "messages": [{"role": "user", "content": f"请生成一段简短的假设性回答：{query}"}],
                    "temperature": 0.3,
                },
            )
            response.raise_for_status()
            payload = response.json()
            content = payload["choices"][0]["message"]["content"].strip()
            return content or query
    except Exception:
        logger.exception("HyDE generation failed, falling back to raw query")
        return query


async def save_upload_to_temp_file(file: UploadFile) -> str:
    suffix = Path(file.filename or "upload.pdf").suffix or ".pdf"
    with tempfile.NamedTemporaryFile(delete=False, suffix=suffix) as temp_file:
        temp_file.write(await file.read())
        return temp_file.name


def cleanup_temp_file(file_path: str | None) -> None:
    if not file_path:
        return
    path = Path(file_path)
    if path.exists():
        path.unlink()


def initialize_runtime(app: FastAPI) -> None:
    BM25_INDEX_DIR.mkdir(parents=True, exist_ok=True)
    try:
        with app.state.embedding_lock:
            if app.state.embedding_model is None:
                app.state.embedding_model = load_embedding_model()
                app.state.model_ready = True
    except Exception:
        app.state.embedding_model = None
        app.state.model_ready = False
        logger.exception("Model status: failed to load")
    try:
        with app.state.milvus_lock:
            if not app.state.milvus_ready:
                connect_to_milvus()
                app.state.milvus_ready = True
    except MilvusOperationError:
        app.state.milvus_ready = False
        logger.exception("Milvus status: unavailable")
    app.state.reranker_model = None


def ensure_embedding_and_milvus(app: FastAPI) -> tuple[HuggingFaceEmbeddings | None, str | None]:
    if app.state.embedding_model is None:
        try:
            with app.state.embedding_lock:
                if app.state.embedding_model is None:
                    app.state.embedding_model = load_embedding_model()
                    app.state.model_ready = True
        except Exception as exc:
            return None, f"Embedding model is unavailable: {exc}"
    if not app.state.milvus_ready:
        try:
            with app.state.milvus_lock:
                if not app.state.milvus_ready:
                    connect_to_milvus()
                    app.state.milvus_ready = True
        except MilvusOperationError as exc:
            return None, str(exc)
    return app.state.embedding_model, None


def ensure_reranker(app: FastAPI) -> tuple[Any | None, str | None]:
    if app.state.reranker_model is None:
        try:
            with app.state.reranker_lock:
                if app.state.reranker_model is None:
                    app.state.reranker_model = load_reranker_model()
        except Exception as exc:
            return None, f"Reranker model is unavailable: {exc}"
    return app.state.reranker_model, None


@asynccontextmanager
async def lifespan(app: FastAPI):
    app.state.embedding_model = None
    app.state.model_ready = False
    app.state.milvus_ready = False
    app.state.reranker_model = None
    app.state.embedding_lock = threading.Lock()
    app.state.milvus_lock = threading.Lock()
    app.state.reranker_lock = threading.Lock()
    threading.Thread(target=initialize_runtime, args=(app,), daemon=True).start()
    yield
    disconnect_from_milvus()


app = FastAPI(
    title="Nexus DeepResearch Python Service",
    description="FastAPI service for PDF parsing, vectorization, BM25 indexing, and retrieval.",
    version="0.2.0",
    lifespan=lifespan,
)


@app.get("/api/health")
async def health() -> dict[str, Any]:
    return {
        "status": "ok",
        "model": MODEL_NAME,
        "milvus": "ok" if app.state.milvus_ready else "down",
        "reranker": "ready" if app.state.reranker_model is not None else "lazy",
    }


@app.post("/api/documents/ingest")
async def ingest_document(
    file: UploadFile = File(...),
    knowledge_base_id: str = Form(...),
    doc_id: str = Form(...),
    file_hash: str = Form(...),
    file_name: str = Form(...),
):
    started_at = time.time()
    temp_file_path: str | None = None
    try:
        embedding_model, runtime_error = ensure_embedding_and_milvus(app)
        if runtime_error:
            return JSONResponse(status_code=503, content={"status": "error", "message": runtime_error})
        temp_file_path = await save_upload_to_temp_file(file)
        documents = load_pdf_documents(temp_file_path)
        chunks = split_documents(documents)
        index_version = int(time.time())
        records: list[dict[str, Any]] = []
        for chunk_index, chunk in enumerate(chunks):
            text = chunk.page_content.strip()
            if not text:
                continue
            page = int(chunk.metadata.get("page", 0)) + 1 if isinstance(chunk.metadata, dict) else None
            chunk_id = f"{doc_id}:{chunk_index}"
            records.append(
                {
                    "id": uuid.uuid4().hex[:64],
                    "doc_id": doc_id,
                    "chunk_id": chunk_id,
                    "file_hash": file_hash,
                    "file_name": file_name,
                    "source_type": "knowledge_base",
                    "source_url": f"kb://{knowledge_base_id}/{doc_id}",
                    "page": page or 0,
                    "chunk_index": chunk_index,
                    "index_version": index_version,
                    "text": text,
                }
            )
        if not records:
            merge_bm25_records(knowledge_base_id, [], index_version)
            return {
                "status": "success",
                "doc_id": doc_id,
                "chunks_count": 0,
                "page_count": len(documents),
                "index_version": index_version,
                "processing_time_ms": int((time.time() - started_at) * 1000),
            }
        embeddings = embed_texts_in_batches(embedding_model, [record["text"] for record in records])
        collection = ensure_collection(knowledge_base_id)
        insert_chunks(collection, records, embeddings)
        merge_bm25_records(knowledge_base_id, records, index_version)
        return {
            "status": "success",
            "doc_id": doc_id,
            "chunks_count": len(records),
            "page_count": len(documents),
            "index_version": index_version,
            "processing_time_ms": int((time.time() - started_at) * 1000),
        }
    except MilvusOperationError as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})
    except Exception as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})
    finally:
        cleanup_temp_file(temp_file_path)


@app.post("/api/search/hybrid")
async def hybrid_search(request: HybridSearchRequest):
    try:
        embedding_model, runtime_error = ensure_embedding_and_milvus(app)
        if runtime_error:
            return JSONResponse(status_code=503, content={"status": "error", "message": runtime_error})
        reranker_model, reranker_error = ensure_reranker(app)
        if reranker_error:
            return JSONResponse(status_code=503, content={"status": "error", "message": reranker_error})
        hyde_answer = request.query
        if request.use_hyde:
            hyde_answer = await generate_hyde_answer(request.query)
        vector_query = embed_query_text(embedding_model, hyde_answer)
        collection = get_collection(request.knowledge_base_id)
        vector_results = milvus_vector_search(collection, vector_query, limit=VECTOR_SEARCH_LIMIT)
        bm25_results = bm25_keyword_search(request.query, request.knowledge_base_id, limit=BM25_SEARCH_LIMIT)
        fused_results = rrf_fuse(vector_results, bm25_results, limit=10)
        reranked_results = rerank_results(request.query, fused_results, top_k=request.top_k, reranker_model=reranker_model)
        results = []
        for item in reranked_results:
            results.append(
                {
                    "chunk_id": item.get("chunk_id"),
                    "doc_id": item.get("doc_id"),
                    "file_name": item.get("file_name"),
                    "page": item.get("page"),
                    "chunk_index": item.get("chunk_index"),
                    "file_hash": item.get("file_hash"),
                    "source_type": item.get("source_type"),
                    "source_url": item.get("source_url"),
                    "text": item.get("text"),
                    "score": float(item.get("rerank_score", item.get("score", 0.0))),
                    "vector_score": item.get("vector_score"),
                    "bm25_rank": item.get("bm25_rank"),
                    "rrf_score": item.get("rrf_score"),
                    "rerank_score": item.get("rerank_score"),
                }
            )
        return {"results": results, "hyde_answer": hyde_answer}
    except MilvusOperationError as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})
    except Exception as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})


@app.delete("/api/collections/{knowledge_base_id}/documents/{doc_id}")
async def delete_document(knowledge_base_id: str, doc_id: str):
    try:
        collection = get_collection(knowledge_base_id)
        if collection is not None:
            collection.delete(expr=f'doc_id == "{doc_id}"')
            collection.flush()
        remove_bm25_records(knowledge_base_id, doc_id)
        return {"status": "success", "doc_id": doc_id}
    except Exception as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})


@app.post("/api/collections/{knowledge_base_id}/rebuild")
async def rebuild_collection(knowledge_base_id: str):
    try:
        collection = get_collection(knowledge_base_id)
        if collection is not None:
            collection.drop()
        index_path = build_bm25_index_path(knowledge_base_id)
        if index_path.exists():
            index_path.unlink()
        return {"status": "success", "knowledge_base_id": knowledge_base_id}
    except Exception as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})


@app.get("/api/collections/{knowledge_base_id}/stats")
async def collection_stats(knowledge_base_id: str):
    try:
        _, runtime_error = ensure_embedding_and_milvus(app)
        if runtime_error:
            return JSONResponse(status_code=503, content={"status": "error", "message": runtime_error})
        collection = get_collection(knowledge_base_id)
        index_data = load_bm25_index_data(knowledge_base_id)
        chunks_count = int(collection.num_entities) if collection is not None else 0
        return {
            "status": "success",
            "kb_id": knowledge_base_id,
            "chunks_count": chunks_count,
            "bm25_records": len(index_data.get("records", [])) if index_data else 0,
        }
    except MilvusOperationError as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})
    except Exception as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})
