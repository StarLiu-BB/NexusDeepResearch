from pathlib import Path
import math
import sys

import pytest
from httpx import ASGITransport, AsyncClient

sys.path.append(str(Path(__file__).resolve().parents[1]))

import main


class FakeDocument:
    def __init__(self, page_content: str, metadata: dict[str, object] | None = None) -> None:
        self.page_content = page_content
        self.metadata = metadata or {}


class FakeEmbeddings:
    def _encode(self, text: str) -> list[float]:
        text = text.lower()
        vector = [0.0] * main.EMBEDDING_DIM
        vector[0] = 1.0 if "人工智能" in text or "ai" in text else 0.0
        vector[1] = 1.0 if "医疗" in text or "诊断" in text else 0.0
        vector[2] = 1.0 if "海洋" in text else 0.0
        vector[3] = 1.0 if "天气" in text else 0.0
        return vector

    def embed_documents(self, texts: list[str]) -> list[list[float]]:
        return [self._encode(text) for text in texts]

    def embed_query(self, text: str) -> list[float]:
        return self._encode(text)


class FakeEntity:
    def __init__(self, payload: dict[str, object]) -> None:
        self.payload = payload

    def get(self, key: str):
        return self.payload.get(key)


class FakeHit:
    def __init__(self, payload: dict[str, object], score: float) -> None:
        self.entity = FakeEntity(payload)
        self.score = score


class FakeCollection:
    def __init__(self) -> None:
        self.rows: list[dict[str, object]] = []
        self.flushed = False

    def create_index(self, *args, **kwargs):
        return None

    def insert(self, data):
        for index in range(len(data[0])):
            self.rows.append(
                {
                    "id": data[0][index],
                    "doc_id": data[1][index],
                    "chunk_id": data[2][index],
                    "file_hash": data[3][index],
                    "file_name": data[4][index],
                    "source_type": data[5][index],
                    "source_url": data[6][index],
                    "page": data[7][index],
                    "chunk_index": data[8][index],
                    "index_version": data[9][index],
                    "text": data[10][index],
                    "embedding": data[11][index],
                }
            )

    def flush(self):
        self.flushed = True

    def load(self, *args, **kwargs):
        return None

    def delete(self, expr: str):
        doc_id = expr.split('"')[1]
        self.rows = [row for row in self.rows if row["doc_id"] != doc_id]

    def drop(self):
        self.rows = []

    @property
    def num_entities(self) -> int:
        return len(self.rows)

    def search(self, data, anns_field, param, limit, output_fields=None, **kwargs):
        query_vector = data[0]
        scored = []
        for row in self.rows:
            embedding = row["embedding"]
            score = sum(left * right for left, right in zip(query_vector[:4], embedding[:4]))
            scored.append((row, score))
        scored.sort(key=lambda item: item[1], reverse=True)
        return [[FakeHit(row, score) for row, score in scored[:limit]]]


class FakeReranker:
    def predict(self, pairs):
        results = []
        for query, text in pairs:
            score = 0.0
            if "人工智能" in text:
                score += 1.0
            if "医疗" in query and "医疗" in text:
                score += 1.0
            if "诊断" in query and "诊断" in text:
                score += 1.0
            if "海洋" in text:
                score -= 0.5
            results.append(score)
        return results


@pytest.fixture
def fake_runtime(monkeypatch: pytest.MonkeyPatch, tmp_path: Path) -> FakeCollection:
    fake_collection = FakeCollection()
    bm25_dir = tmp_path / "bm25_indexes"

    async def fake_hyde(query: str) -> str:
        return f"{query}。人工智能可用于医疗诊断和辅助决策。"

    monkeypatch.setattr(main, "BM25_INDEX_DIR", bm25_dir)
    monkeypatch.setattr(main, "load_embedding_model", lambda: FakeEmbeddings())
    monkeypatch.setattr(main, "load_reranker_model", lambda: FakeReranker())
    monkeypatch.setattr(main, "connect_to_milvus", lambda: None)
    monkeypatch.setattr(main, "disconnect_from_milvus", lambda: None)
    monkeypatch.setattr(
        main,
        "load_pdf_documents",
        lambda _: [
            FakeDocument(page_content="人工智能可以帮助医生进行医疗诊断，并提升影像分析效率。", metadata={"page": 0}),
            FakeDocument(page_content="海洋天气主要受季风和洋流影响，与医疗诊断无关。", metadata={"page": 1}),
        ],
    )
    monkeypatch.setattr(main, "ensure_collection", lambda _: fake_collection)
    monkeypatch.setattr(main, "get_collection", lambda _: fake_collection)
    monkeypatch.setattr(main, "generate_hyde_answer", fake_hyde)
    return fake_collection


@pytest.mark.asyncio
async def test_health_endpoint(fake_runtime: FakeCollection):
    async with main.app.router.lifespan_context(main.app):
        transport = ASGITransport(app=main.app)
        async with AsyncClient(transport=transport, base_url="http://testserver") as client:
            response = await client.get("/api/health")

    assert response.status_code == 200
    payload = response.json()
    assert payload["status"] == "ok"
    assert payload["model"] == "BAAI/bge-m3"
    assert payload["milvus"] in {"ok", "down"}


@pytest.mark.asyncio
async def test_ingest_search_delete_and_rebuild(fake_runtime: FakeCollection, tmp_path: Path):
    temp_upload = tmp_path / "mock.txt"
    temp_upload.write_text("mock pdf content", encoding="utf-8")

    async with main.app.router.lifespan_context(main.app):
        transport = ASGITransport(app=main.app)
        async with AsyncClient(transport=transport, base_url="http://testserver") as client:
            with temp_upload.open("rb") as file_handle:
                ingest_response = await client.post(
                    "/api/documents/ingest",
                    files={"file": ("mock.txt", file_handle, "text/plain")},
                    data={
                        "knowledge_base_id": "kb-test",
                        "doc_id": "doc-1",
                        "file_hash": "hash-1",
                        "file_name": "mock.txt",
                    },
                )
            assert ingest_response.status_code == 200
            ingest_payload = ingest_response.json()
            assert ingest_payload["status"] == "success"
            assert ingest_payload["chunks_count"] >= 2
            assert ingest_payload["doc_id"] == "doc-1"

            search_response = await client.post(
                "/api/search/hybrid",
                json={
                    "query": "人工智能如何用于医疗诊断？",
                    "knowledge_base_id": "kb-test",
                    "top_k": 3,
                },
            )
            stats_response = await client.get("/api/collections/kb-test/stats")
            stats_payload = stats_response.json()
            delete_response = await client.delete("/api/collections/kb-test/documents/doc-1")
            rebuild_response = await client.post("/api/collections/kb-test/rebuild")

    assert search_response.status_code == 200
    payload = search_response.json()
    assert payload["hyde_answer"]
    assert payload["results"]
    first_result = payload["results"][0]
    assert isinstance(first_result["score"], float)
    assert first_result["text"]
    assert first_result["doc_id"] == "doc-1"
    assert first_result["chunk_id"]
    assert "人工智能" in first_result["text"]

    assert stats_response.status_code == 200
    assert stats_payload["chunks_count"] == 2

    assert delete_response.status_code == 200
    assert delete_response.json()["status"] == "success"
    assert fake_runtime.num_entities == 0

    assert rebuild_response.status_code == 200
    assert rebuild_response.json()["status"] == "success"

    embedding_model = main.app.state.embedding_model
    vector_query = main.embed_query_text(embedding_model, "人工智能如何用于医疗诊断？")
    vector_results = main.milvus_vector_search(fake_runtime, vector_query, limit=3)
    assert math.isfinite(vector_results[0]["vector_score"]) if vector_results else True
