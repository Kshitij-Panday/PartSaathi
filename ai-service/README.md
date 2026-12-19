# PartSaathi local MiniLM ranker

**Local only.** The [submitted Render demo](../docs/render-deployment.md#sizing-and-ai-decision) uses `HYBRID_SEARCH_ENABLED=false`. Both OCR workflows run in the browser independently of this service.

Spring owns inventory, sessions, compatibility, SOS dispatch and reservations. This optional service computes cosine similarity on CPU with a pinned 384-dimensional MiniLM model. It has no database client or supplier credentials. Keep it on the same trusted machine as Spring.

## Windows setup

Use Python 3.12 x64. From the repository root, in a separate PowerShell window without application credentials, run

```powershell
Set-Location ai-service
py -3.12 -m venv .venv
$python = ".\.venv\Scripts\python.exe"
& $python -m pip install "torch==2.9.1+cpu" --index-url https://download.pytorch.org/whl/cpu
& $python -m pip install -r requirements.txt
& $python -m app.download
```

If Python is managed with uv, use these commands instead

```powershell
Set-Location ai-service
uv venv --python 3.12
uv pip install "torch==2.9.1+cpu" --index-url https://download.pytorch.org/whl/cpu
uv pip install -r requirements.txt
$python = ".\.venv\Scripts\python.exe"
& $python -m app.download
```

The explicit first download uses public Hugging Face files for `sentence-transformers/all-MiniLM-L6-v2` at revision `1110a243fdf4706b3f48f1d95db1a4f5529b4d41`. It validates the weights against SHA-256. Keep the ignored `model-cache/<revision>` directory for subsequent starts. An offline installation can copy that complete trusted directory. No paid service, GPU, token or training is required.

## Start and verify

From `ai-service` run one worker on a free loopback port

```powershell
$env:HF_HUB_OFFLINE = "1"
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 127.0.0.1 --port 8001 --no-proxy-headers --no-access-log
```

In another window run

```powershell
Invoke-RestMethod http://127.0.0.1:8001/health
Invoke-RestMethod http://127.0.0.1:8001/ready
```

Health reports loading, ready or failed, model, revision and initialization timings. Readiness returns HTTP 503 until the warm-up succeeds. On failure check that the CPU wheel imports and the cache is complete. Run `python -m app.download` using the virtual environment with internet access, then restart. Check for an occupied port if health is unreachable. Initial Windows native module imports may be slow. Never expose this process through a public listener or proxy. It rejects remote peers and browser origins and has no CORS or public API docs. Local processes are trusted. A future split-host deployment needs private networking and authenticated service transport plus an explicit change to both loopback checks.

## Spring and React

From the repository root use the [memory profile or an isolated local database](../docs/setup.md) in the Spring window. Check existing processes before starting. Configure the existing backend on its next launch

```powershell
$env:HYBRID_SEARCH_ENABLED = "true"
$env:HYBRID_SEARCH_URL = "http://127.0.0.1:8001"
$env:HYBRID_SEARCH_TIMEOUT_MS = "1500"
mvn.cmd -f backend/pom.xml spring-boot:run
```

Start the existing frontend in its own window with `npm.cmd --prefix frontend run dev`. React only calls Spring. To disable inference set `$env:HYBRID_SEARCH_ENABLED = "false"` and restart Spring. This is also the default. Exact and structured search remain available. No changes to WhatsApp configuration are required.

## Verification

Run `.\.venv\Scripts\python.exe -m pytest -q` from this directory. Without a cache the real CPU test skips. For the benchmark, package the existing application with Maven, start the local ranker on 8001 and configure Spring datasource variables for a **fresh disposable** loopback PostgreSQL database named `search_test_<lowercase letters or digits>`. Set the password securely through the environment. Leave ports 18451 and 18452 free. Run `.\.venv\Scripts\python.exe evaluate.py`. It creates test accounts and inventory, restarts isolated loopback Java processes with messaging disabled, prints per-query results and measures the ranker's process CPU and memory. See [architecture, contract and measurements](../docs/hybrid-search.md).
