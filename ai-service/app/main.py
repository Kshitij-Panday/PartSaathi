import asyncio
from contextlib import asynccontextmanager
from threading import BoundedSemaphore

from fastapi import FastAPI, HTTPException, Request, Response
from fastapi.exceptions import RequestValidationError
from pydantic import BaseModel, ConfigDict, Field, model_validator

from .embedding_service import MODEL, REVISION, Ranker


class Payload(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)


class Candidate(Payload):
    id: str = Field(pattern=r"^[a-zA-Z0-9_-]{1,32}$")
    text: str = Field(min_length=1, max_length=512)


class Search(Payload):
    query: str = Field(min_length=1, max_length=256)
    candidates: list[Candidate] = Field(min_length=1, max_length=32)

    @model_validator(mode="after")
    def unique_ids(self):
        if len({c.id for c in self.candidates}) != len(self.candidates):
            raise ValueError("Duplicate candidate ID")
        return self


@asynccontextmanager
async def lifespan(app):
    app.state.ranker = Ranker()
    task = asyncio.create_task(asyncio.to_thread(app.state.ranker.initialize))
    yield
    await task


app = FastAPI(lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)
capacity = BoundedSemaphore(2)


@app.middleware("http")
async def internal(request: Request, call_next):
    if request.headers.get("origin") or request.client.host not in ("127.0.0.1", "::1"):
        return Response(status_code=403)
    if request.method == "POST":
        length = request.headers.get("content-length", "")
        if (not length.isdecimal() or len(length) > 6 or int(length) > 110_000
                or "transfer-encoding" in request.headers):
            return Response(status_code=413)
    return await call_next(request)


@app.exception_handler(RequestValidationError)
async def invalid(request, exc):
    return Response("Invalid rank input", status_code=422)


@app.get("/health")
@app.get("/ready")
async def status(request: Request, response: Response):
    ranker = app.state.ranker
    data = dict(model=MODEL, revision=REVISION, state=ranker.state,
                load_ms=ranker.load_ms, warm_ms=ranker.warm_ms)
    if ranker.state == "failed":
        data["error"] = "Check the CPU dependencies and run python -m app.download, then restart."
    if request.url.path == "/ready" and ranker.state != "ready":
        response.status_code = 503
    return data


@app.post("/rank")
def rank(body: Search):
    ranker = app.state.ranker
    if ranker.state != "ready" or not capacity.acquire(blocking=False):
        raise HTTPException(503, "Model unavailable or busy")
    try:
        values = ranker.scores([body.query, *(c.text for c in body.candidates)])
        return dict(model=MODEL, results=[dict(id=c.id, similarity=value)
                                         for c, value in zip(body.candidates, values, strict=True)])
    except Exception:
        raise HTTPException(503, "Inference unavailable") from None
    finally:
        capacity.release()
