from pathlib import Path
from time import perf_counter

MODEL = "sentence-transformers/all-MiniLM-L6-v2"
REVISION = "1110a243fdf4706b3f48f1d95db1a4f5529b4d41"
CACHE = Path(__file__).resolve().parents[1] / "model-cache" / REVISION


def load_model():
    import torch
    from sentence_transformers import SentenceTransformer

    torch.set_num_threads(2)
    return SentenceTransformer(str(CACHE), device="cpu", local_files_only=True,
                               trust_remote_code=False, model_kwargs={"use_safetensors": True})


class Ranker:
    def __init__(self):
        self.state = "loading"
        self.load_ms = self.warm_ms = None

    def initialize(self, factory=load_model):
        start = perf_counter()
        try:
            self.model = factory()
            if self.model.get_sentence_embedding_dimension() != 384:
                raise ValueError("Unexpected model dimensions")
            warm = perf_counter()
            self.load_ms = round(1000 * (warm - start))
            self.scores(["motor bearing", "sealed bearing"])
            self.warm_ms = round(1000 * (perf_counter() - warm))
            self.state = "ready"
        except Exception:
            self.state = "failed"

    def scores(self, texts):
        # Encode each distinct product description once per request, even across suppliers.
        unique = list(dict.fromkeys(texts))
        vectors = self.model.encode(unique, batch_size=16, convert_to_numpy=True,
                                    normalize_embeddings=True, show_progress_bar=False)
        scores = dict(zip(unique, (vectors @ vectors[0]).clip(-1, 1).tolist(), strict=True))
        return [scores[t] for t in texts[1:]]
