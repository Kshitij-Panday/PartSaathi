import numpy as np
import pytest
from fastapi.testclient import TestClient

from app.embedding_service import Ranker, CACHE, load_model
from app.main import app

PAYLOAD = {"query": "bearing", "candidates": [
    {"id": "c2", "text": "belt"}, {"id": "c1", "text": "bearing"}]}


class Model:
    def get_sentence_embedding_dimension(self):
        return 384

    def encode(self, texts, **kwargs):
        assert kwargs["normalize_embeddings"]
        self.inputs = texts
        return np.eye(384)[[int(t == "bearing") for t in texts]]


@pytest.fixture
def client(monkeypatch):
    init = Ranker.initialize
    monkeypatch.setattr(Ranker, "initialize", lambda self, factory=None: init(self, factory) if factory else None)
    with TestClient(app, client=("127.0.0.1", 5000)) as http:
        assert http.get("/ready").status_code == 503
        init(app.state.ranker, Model)
        yield http


def test_batch_and_ids(client):
    assert client.get("/health").json()["state"] == "ready"
    assert client.get("/ready").status_code == 200
    for _ in range(2):
        assert client.post("/rank", json=PAYLOAD).json()["results"] == [
            {"id": "c2", "similarity": 0}, {"id": "c1", "similarity": 1}]
        assert app.state.ranker.model.inputs == ["bearing", "belt"]


@pytest.mark.parametrize("change", [
    {"query": " "}, {"query": "x"*257}, {"query": 10}, {"seller": 1},
    {"candidates": []}, {"candidates": PAYLOAD["candidates"] * 2},
    {"candidates": [{"id": "1", "text": "x"*513}]},
    {"candidates": [{"id": str(i), "text": "test"} for i in range(33)]}
])
def test_validation(client, change):
    assert client.post("/rank", json=PAYLOAD | change).status_code == 422


def test_limits(client):
    assert client.post("/rank", content=b"x"*120000).status_code == 413
    assert client.post("/rank", json=PAYLOAD, headers={"Origin": "null"}).status_code == 403


def test_unavailable(client):
    app.state.ranker.model = None
    assert client.post("/rank", json=PAYLOAD).status_code == 503
    ranker = Ranker()
    ranker.initialize(lambda: None)
    app.state.ranker = ranker
    assert client.get("/health").json()["state"] == "failed"
    assert client.get("/ready").status_code == 503
    assert client.post("/rank", json=PAYLOAD).status_code == 503


@pytest.mark.skipif(not CACHE.exists(), reason="Run python -m app.download")
def test_real_cpu():
    model = load_model()
    assert model.device.type == "cpu"
    assert model.encode(["sealed bearing"]).shape == (1, 384)
    ranker = Ranker()
    ranker.initialize(lambda: model)
    assert ranker.state == "ready"
    near, far = ranker.scores(["sealed bearing", "sealed ball bearing", "proximity switch"])
    assert near > far
