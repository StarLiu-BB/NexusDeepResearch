from pathlib import Path
import math
import sys

import pytest
from httpx import ASGITransport, AsyncClient
from langchain_core.documents import Document

sys.path.append(str(Path(__file__).resolve().parents[1]))

import main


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

    def __init__(self, text: str) -> None:
        self._text = text

    def get(self, key: str):
        if key == "text":
            return self._text
        return None


class FakeHit:

    def __init__(self, text: str, score: float) -> None:
        self.entity = FakeEntity(text)
        self.score = score


class FakeCollection:

    def __init__(self) -> None:
        self.ids: list[str] = []
        self.texts: list[str] = []
        self.embeddings: list[list[float]] = []
        self.flushed = False

    def create_index(self, *args, **kwargs):
        return None

    def insert(self, data):
        self.ids.extend(data[0])
        self.texts.extend(data[1])
        self.embeddings.extend(data[2])

    def flush(self):
        self.flushed = True

    def load(self, *args, **kwargs):
        return None

    @property
    def num_entities(self) -> int:
        return len(self.texts)

    def search(self, data, anns_field, param, limit, output_fields=None, **kwargs):
        query_vector = data[0]
        scored = []
        for text, embedding in zip(self.texts, self.embeddings):
            score = sum(left * right for left, right in zip(query_vector[:4], embedding[:4]))
            scored.append((text, score))
        scored.sort(key=lambda item: item[1], reverse=True)
        return [[FakeHit(text, score) for text, score in scored[:limit]]]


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
            Document(page_content="人工智能可以帮助医生进行医疗诊断，并提升影像分析效率。"),
            Document(page_content="海洋天气主要受季风和洋流影响，与医疗诊断无关。"),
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
    assert response.json() == {"status": "ok", "model": "BAAI/bge-m3"}


@pytest.mark.asyncio
async def test_ingest_and_hybrid_search(fake_runtime: FakeCollection, tmp_path: Path):
    temp_upload = tmp_path / "mock.txt"
    temp_upload.write_text("mock pdf content", encoding="utf-8")

    async with main.app.router.lifespan_context(main.app):
        transport = ASGITransport(app=main.app)
        async with AsyncClient(transport=transport, base_url="http://testserver") as client:
            with temp_upload.open("rb") as file_handle:
                ingest_response = await client.post(
                    "/api/documents/ingest",
                    files={"file": ("mock.txt", file_handle, "text/plain")},
                    data={"knowledge_base_id": "kb-test"},
                )

            assert ingest_response.status_code == 200
            assert ingest_response.json()["status"] == "success"
            assert ingest_response.json()["chunks_count"] >= 2

            search_response = await client.post(
                "/api/search/hybrid",
                json={
                    "query": "人工智能如何用于医疗诊断？",
                    "knowledge_base_id": "kb-test",
                    "top_k": 3,
                },
            )

            stats_response = await client.get("/api/collections/kb-test/stats")

    assert search_response.status_code == 200
    payload = search_response.json()
    assert payload["hyde_answer"]
    assert payload["results"]
    assert isinstance(payload["results"][0]["score"], float)
    assert payload["results"][0]["text"]
    assert "人工智能" in payload["results"][0]["text"]

    assert stats_response.status_code == 200
    assert stats_response.json()["chunks_count"] == fake_runtime.num_entities

    embedding_model = main.app.state.embedding_model
    vector_query = main.embed_query_text(embedding_model, "人工智能如何用于医疗诊断？")
    vector_results = main.milvus_vector_search(fake_runtime, vector_query, limit=3)
    bm25_results = main.bm25_keyword_search("人工智能如何用于医疗诊断？", "kb-test", limit=3)
    hybrid_results = payload["results"]

    print("vector_scores", [(item["text"], round(float(item["score"]), 4)) for item in vector_results])
    print("bm25_scores", [(item["text"], round(float(item["score"]), 4)) for item in bm25_results])
    print("hybrid_scores", [(item["text"], round(float(item["score"]), 4)) for item in hybrid_results])

    assert vector_results[0]["text"]
    assert bm25_results[0]["text"]
    assert hybrid_results[0]["text"]
    assert math.isfinite(hybrid_results[0]["score"])
