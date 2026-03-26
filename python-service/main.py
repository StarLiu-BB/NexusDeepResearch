import logging
import os
import pickle
import re
import tempfile
import threading
import uuid
from contextlib import asynccontextmanager
from pathlib import Path
from typing import Any

import httpx
from fastapi import FastAPI, File, Form, UploadFile
from fastapi.responses import JSONResponse
from langchain_community.document_loaders import PyPDFLoader
from langchain_core.documents import Document
from langchain_huggingface import HuggingFaceEmbeddings
from langchain_text_splitters import RecursiveCharacterTextSplitter
from pydantic import BaseModel, Field
from pymilvus import Collection, CollectionSchema, DataType, FieldSchema, connections, utility
from rank_bm25 import BM25Okapi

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


def load_embedding_model() -> HuggingFaceEmbeddings:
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
    try:
        connections.connect(alias=MILVUS_ALIAS, host=MILVUS_HOST, port=MILVUS_PORT)
        logger.info("Connected to Milvus at %s:%s", MILVUS_HOST, MILVUS_PORT)
    except Exception as exc:
        logger.exception("Failed to connect to Milvus")
        raise MilvusOperationError(str(exc)) from exc


def disconnect_from_milvus() -> None:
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


def load_pdf_documents(file_path: str) -> list[Document]:
    return PyPDFLoader(file_path).load()


def split_documents(documents: list[Document]) -> list[Document]:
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


def deduplicate_texts(texts: list[str]) -> list[str]:
    return list(dict.fromkeys(texts))


def load_bm25_index_data(knowledge_base_id: str) -> dict[str, Any] | None:
    index_path = build_bm25_index_path(knowledge_base_id)
    if not index_path.exists():
        return None

    with index_path.open("rb") as file_handle:
        data = pickle.load(file_handle)

    if "bm25" not in data and "texts" in data:
        tokenized_texts = [tokenize_for_bm25(text) for text in data["texts"]]
        data["bm25"] = BM25Okapi(tokenized_texts)

    return data


def build_and_save_bm25_index(knowledge_base_id: str, new_texts: list[str]) -> None:
    existing_data = load_bm25_index_data(knowledge_base_id)
    existing_texts = existing_data.get("texts", []) if existing_data else []
    merged_texts = deduplicate_texts(existing_texts + new_texts)
    tokenized_texts = [tokenize_for_bm25(text) for text in merged_texts]
    bm25 = BM25Okapi(tokenized_texts) if tokenized_texts else BM25Okapi([["empty"]])

    index_path = build_bm25_index_path(knowledge_base_id)
    with index_path.open("wb") as file_handle:
        pickle.dump({"bm25": bm25, "texts": merged_texts}, file_handle)


def get_collection(knowledge_base_id: str) -> Collection | None:
    collection_name = build_collection_name(knowledge_base_id)
    try:
        if utility.has_collection(collection_name, using=MILVUS_ALIAS):
            return Collection(name=collection_name, using=MILVUS_ALIAS)
        return None
    except Exception as exc:
        raise MilvusOperationError(f"Failed to access Milvus collection: {exc}") from exc


def ensure_collection(knowledge_base_id: str) -> Collection:
    existing_collection = get_collection(knowledge_base_id)
    if existing_collection is not None:
        return existing_collection

    collection_name = build_collection_name(knowledge_base_id)

    try:
        fields = [
            FieldSchema(
                name="id",
                dtype=DataType.VARCHAR,
                is_primary=True,
                auto_id=False,
                max_length=64,
            ),
            FieldSchema(
                name="text",
                dtype=DataType.VARCHAR,
                max_length=65535,
            ),
            FieldSchema(
                name="embedding",
                dtype=DataType.FLOAT_VECTOR,
                dim=EMBEDDING_DIM,
            ),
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


def insert_chunks(collection: Collection, texts: list[str], embeddings: list[list[float]]) -> None:
    try:
        ids = [uuid.uuid4().hex[:64] for _ in texts]
        collection.insert([ids, texts, embeddings])
        collection.flush()
    except Exception as exc:
        raise MilvusOperationError(f"Failed to write vectors to Milvus: {exc}") from exc


def extract_text_from_hit(hit: Any) -> str:
    if isinstance(hit, dict):
        if "text" in hit:
            return str(hit["text"])
        entity = hit.get("entity")
        if isinstance(entity, dict) and "text" in entity:
            return str(entity["text"])

    entity = getattr(hit, "entity", None)
    if entity is not None:
        getter = getattr(entity, "get", None)
        if callable(getter):
            value = getter("text")
            if value is not None:
                return str(value)

    getter = getattr(hit, "get", None)
    if callable(getter):
        value = getter("text")
        if value is not None:
            return str(value)

    fields = getattr(hit, "fields", None)
    if isinstance(fields, dict) and "text" in fields:
        return str(fields["text"])

    return ""


def extract_score_from_hit(hit: Any) -> float:
    if isinstance(hit, dict):
        if "score" in hit and hit["score"] is not None:
            return float(hit["score"])
        if "distance" in hit and hit["distance"] is not None:
            return float(hit["distance"])

    score = getattr(hit, "score", None)
    if score is not None:
        return float(score)

    distance = getattr(hit, "distance", None)
    if distance is not None:
        return float(distance)

    return 0.0


def milvus_vector_search(collection: Collection | None, query_vector: list[float], limit: int = VECTOR_SEARCH_LIMIT) -> list[dict[str, Any]]:
    if collection is None:
        return []

    try:
        collection.load()
        results = collection.search(
            data=[query_vector],
            anns_field="embedding",
            param={"metric_type": "COSINE", "params": {"nprobe": 16}},
            limit=limit,
            output_fields=["text"],
        )
    except Exception as exc:
        raise MilvusOperationError(f"Failed to query Milvus: {exc}") from exc

    search_hits = results[0] if results else []
    output: list[dict[str, Any]] = []
    for hit in search_hits:
        text = extract_text_from_hit(hit)
        if not text:
            continue
        output.append({"text": text, "score": float(extract_score_from_hit(hit))})
    return output


def bm25_keyword_search(query: str, knowledge_base_id: str, limit: int = BM25_SEARCH_LIMIT) -> list[dict[str, Any]]:
    index_data = load_bm25_index_data(knowledge_base_id)
    if not index_data:
        return []

    texts = index_data.get("texts", [])
    if not texts:
        return []

    bm25: BM25Okapi = index_data["bm25"]
    query_tokens = tokenize_for_bm25(query)
    scores = bm25.get_scores(query_tokens)
    ranked_indices = sorted(range(len(texts)), key=lambda idx: float(scores[idx]), reverse=True)[:limit]

    return [
        {"text": texts[idx], "score": float(scores[idx])}
        for idx in ranked_indices
        if texts[idx]
    ]


def rrf_fuse(
    vector_results: list[dict[str, Any]],
    bm25_results: list[dict[str, Any]],
    limit: int = 10,
) -> list[dict[str, Any]]:
    fused_scores: dict[str, float] = {}

    for rank, item in enumerate(vector_results):
        fused_scores[item["text"]] = fused_scores.get(item["text"], 0.0) + 1.0 / (RRF_K + rank + 1)

    for rank, item in enumerate(bm25_results):
        fused_scores[item["text"]] = fused_scores.get(item["text"], 0.0) + 1.0 / (RRF_K + rank + 1)

    ranked = sorted(fused_scores.items(), key=lambda pair: pair[1], reverse=True)[:limit]
    return [{"text": text, "score": float(score)} for text, score in ranked]


def rerank_results(query: str, candidate_texts: list[str], top_k: int, reranker_model: Any) -> list[dict[str, Any]]:
    if not candidate_texts:
        return []

    pairs = [(query, text) for text in candidate_texts]
    scores = reranker_model.predict(pairs)
    reranked = sorted(
        (
            {"text": text, "score": float(score)}
            for text, score in zip(candidate_texts, scores)
        ),
        key=lambda item: item["score"],
        reverse=True,
    )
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
                    "messages": [
                        {"role": "user", "content": f"请生成一段简短的假设性回答：{query}"}
                    ],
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
        logger.info("Model status: loaded")
    except Exception:
        app.state.embedding_model = None
        app.state.model_ready = False
        logger.exception("Model status: failed to load")

    try:
        with app.state.milvus_lock:
            if not app.state.milvus_ready:
                connect_to_milvus()
                app.state.milvus_ready = True
        logger.info("Milvus status: connected")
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
    logger.info("Runtime initialization scheduled in background")
    threading.Thread(target=initialize_runtime, args=(app,), daemon=True).start()
    yield
    disconnect_from_milvus()


app = FastAPI(
    title="Nexus DeepResearch Python Service",
    description="FastAPI service for PDF parsing, vectorization, BM25 indexing, and retrieval.",
    version="0.1.0",
    lifespan=lifespan,
)


@app.get("/api/health")
async def health() -> dict[str, str]:
    return {"status": "ok", "model": MODEL_NAME}


@app.post("/api/documents/ingest")
async def ingest_document(
    file: UploadFile = File(...),
    knowledge_base_id: str = Form(...),
):
    temp_file_path: str | None = None

    try:
        embedding_model, runtime_error = ensure_embedding_and_milvus(app)
        if runtime_error:
            return JSONResponse(status_code=503, content={"status": "error", "message": runtime_error})

        temp_file_path = await save_upload_to_temp_file(file)
        documents = load_pdf_documents(temp_file_path)
        chunks = split_documents(documents)
        texts = [chunk.page_content.strip() for chunk in chunks if chunk.page_content.strip()]

        if not texts:
            build_and_save_bm25_index(knowledge_base_id, [])
            return {"status": "success", "chunks_count": 0, "kb_id": knowledge_base_id}

        embeddings = embed_texts_in_batches(embedding_model, texts)
        collection = ensure_collection(knowledge_base_id)
        insert_chunks(collection, texts, embeddings)
        build_and_save_bm25_index(knowledge_base_id, texts)

        return {
            "status": "success",
            "chunks_count": len(texts),
            "kb_id": knowledge_base_id,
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
        reranked_results = rerank_results(
            request.query,
            [item["text"] for item in fused_results],
            top_k=request.top_k,
            reranker_model=reranker_model,
        )

        return {"results": reranked_results, "hyde_answer": hyde_answer}
    except MilvusOperationError as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})
    except Exception as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})


@app.get("/api/collections/{knowledge_base_id}/stats")
async def collection_stats(knowledge_base_id: str):
    try:
        _, runtime_error = ensure_embedding_and_milvus(app)
        if runtime_error:
            return JSONResponse(status_code=503, content={"status": "error", "message": runtime_error})

        collection = get_collection(knowledge_base_id)
        chunks_count = int(collection.num_entities) if collection is not None else 0
        return {"status": "success", "kb_id": knowledge_base_id, "chunks_count": chunks_count}
    except MilvusOperationError as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})
    except Exception as exc:
        return JSONResponse(status_code=500, content={"status": "error", "message": str(exc)})
