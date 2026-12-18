"""Black-box retrieval benchmark. Requires a fresh, disposable local PostgreSQL DB and the packaged jar."""
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
from math import ceil
import os
from pathlib import Path
import re
from statistics import mean
import subprocess
from time import perf_counter, sleep
from uuid import uuid4

import httpx
import psutil

API = "http://127.0.0.1:18451"
AI = "http://127.0.0.1:8001"
PASSWORD = uuid4().hex
# Seed includes 6205-2RS (three sellers), 6205-ZZ and B-42 BELT.
STOCK = [
    ("6206-2RS", "SKF", "BEARING", "Rubber sealed ball bearing", {"bore": "30mm"}),
    ("6305-2RS", "SKF", "BEARING", "Double rubber sealed industrial motor bearing", {"bore": "25mm"}),
    ("6204-OPEN", "NSK", "BEARING", "Open radial bearing", {"bore": "20mm"}),
    ("NU205", "FAG", "BEARING", "Cylindrical roller bearing", {"bore": "25mm"}),
    ("THR100", "NTN", "BEARING", "Axial thrust bearing", {}),
    ("FL205", "INA", "BEARING", "Flange bearing housing", {}),
    ("3RG4012", "SIEMENS", "SENSOR", "Inductive proximity detector", {"voltage": "24V", "outputType": "PNP"}),
    ("E3Z100", "OMRON", "SENSOR", "Photoelectric sensor for conveyors", {"voltage": "12V"}),
    ("PRX225", "OMRON", "SENSOR", "Capacitive proximity sensor", {"voltage": "24V", "outputType": "NPN"}),
    ("RTD308", "ABB", "SENSOR", "Temperature probe", {"voltage": "5V"}),
    ("MTR440", "ABB", "MOTOR", "Induction drive", {"power": "2.2kW", "voltage": "415V", "rpm": "1500"}),
    ("MTR212", "SIEMENS", "MOTOR", "Small geared motor", {"power": "1.5kW", "voltage": "230V"}),
    ("VB900", "GATES", "BELT", "Compressor V belt", {"profile": "B", "length": "900mm"}),
    ("TB100", "FENNER", "BELT", "Synchronous timing belt", {"profile": "A"}),
    ("VLV120", "FESTO", "VALVE", "Pneumatic solenoid valve", {}),
    ("ATG-SMOKE-08EA4BB0-001", "ABB", "OTHER", "Oil transfer pump", {}),
]
# Labels describe relevance, including review-only catalogue leads, never fitness.
CASES = [
    ("exact", "6205-2RS", ["6205-2RS", "6205-ZZ"]),
    ("exact", "B-42 BELT", ["B-42 BELT"]),
    ("exact", "3RG4012", ["3RG4012"]),
    ("exact", "Need Siemens sensor 3RG4012", ["3RG4012"]),
    ("exact", "pump ATG-SMOKE-08EA4BB0-001", ["ATG-SMOKE-08EA4BB0-001"]),
    ("exact", "Need SKF bearing 6205-2RS urgently", ["6205-2RS", "6205-ZZ"]),
    ("manufacturer", "SKF bearing", ["6206-2RS", "6305-2RS"]),
    ("manufacturer", "Siemens proximity sensor", ["3RG4012"]),
    ("manufacturer", "Schaeffler roller bearing", ["NU205"]),
    ("manufacturer", "ABB motor", ["MTR440"]),
    ("description", "sealed bearing for industrial motor", ["6305-2RS", "6205-2RS", "6206-2RS"]),
    ("description", "double rubber sealed bearing", ["6305-2RS", "6205-2RS", "6206-2RS"]),
    ("description", "industrial V belt for compressor", ["VB900"]),
    ("description", "sensor to measure heat", ["RTD308"]),
    ("description", "sensor that uses light", ["E3Z100"]),
    ("description", "bearing for axial forces", ["THR100"]),
    ("category", "sensors", ["3RG4012", "PRX225", "RTD308", "E3Z100"]),
    ("category", "valve", ["VLV120"]),
    ("spec", "bearing 25 mm bore", ["6205-2RS", "6205-ZZ", "6305-2RS", "NU205"]),
    ("spec", "motor 415 V 2.2 kW", ["MTR440"]),
    ("spec", "24V PNP sensor", ["3RG4012"]),
    ("spec", "belt profile B", ["VB900", "B-42 BELT"]),
    ("typo", "62052RS", ["6205-2RS"]),
    ("typo", "rubber sealed bering", ["6305-2RS", "6206-2RS", "6205-2RS"]),
    ("abbreviation", "SKF brg", ["6305-2RS", "6206-2RS"]),
    ("missing", "roller bearing", ["NU205"]),
    ("ambiguous", "proximity", ["3RG4012", "PRX225"]),
    ("empty", "xylophone", []),
    ("empty", "QZX999999", []),
]
FORBIDDEN = {"bearing 25 mm bore": {"6206-2RS", "6204-OPEN"}, "motor 415 V 2.2 kW": {"MTR212"},
             "24V PNP sensor": {"PRX225", "E3Z100", "RTD308"}, "belt profile B": {"TB100"}}


@contextmanager
def spring(mode):
    jar = Path(__file__).resolve().parents[1] / "backend/target/app.jar"
    env = dict(os.environ, WHATSAPP_ENABLED="false", HYBRID_SEARCH_ENABLED=str(mode != "rules").lower(),
               HYBRID_SEARCH_URL=AI if mode != "down" else "http://127.0.0.1:18452")
    with subprocess.Popen(["java", "-jar", str(jar), "--server.address=127.0.0.1", "--server.port=18451"],
                          env=env, stdout=subprocess.DEVNULL) as proc:
        try:
            with httpx.Client(base_url=API, headers={"X-PartSaathi": "1"}, trust_env=False) as client:
                for _ in range(150):
                    if proc.poll() is not None:
                        raise RuntimeError("Spring failed to start")
                    try:
                        if client.get("/auth/me").status_code == 401:
                            break
                    except httpx.ConnectError:
                        pass
                    sleep(.2)
                else:
                    raise RuntimeError("Spring startup timeout")
                yield client
        finally:
            if proc.poll() is None:
                proc.terminate()


def seed(client):
    account = client.post("/auth/register", json=dict(username="evalsupplier", password=PASSWORD,
                                                      role="supplier")).raise_for_status().json()
    for part, make, category, desc, specs in STOCK:
        client.post("/inventory", json=dict(sellerId=account["sellerId"], quantity=2, manufacturer=make,
                    category=category, partNumber=part, description=desc, specifications=specs)).raise_for_status()
    client.cookies.clear()
    client.post("/auth/register", json=dict(username="evalbuyer", password=PASSWORD, role="buyer")).raise_for_status()


def search(client, query, legacy=False):
    start = perf_counter()
    if legacy:
        params = {"partNumber": query}
        rows = client.get("/inventory/search", params=params).raise_for_status().json()
        alts = client.get("/inventory/alternatives", params=params).raise_for_status().json()
        rows.extend(row for row in alts["alternatives"] if row["availableInventory"])
        state = "legacy"
    else:
        response = client.post("/inventory/search", json={"query": query}).raise_for_status().json()
        rows, state = response["results"], response["semanticStatus"]
    return rows, state, (perf_counter() - start) * 1000


def times(values):
    return [round(x, 2) for x in (mean(values), *(sorted(values)[ceil(len(values)*q)-1] for q in (.5, .95)))]


def evaluate(client, mode):
    recalls, precisions, rr, latencies = [], [], [], []
    ranked = leak = exact = brand = spec = gates = empty = 0
    for kind, query, relevant in CASES:
        rows, state, ms = search(client, query, mode == "legacy")
        latencies.append(ms)
        ranked += state == "RANKED"
        if state == "UNAVAILABLE":
            raise RuntimeError("Unexpected fallback")
        parts = list(dict.fromkeys(row["partNumber"] for row in rows))
        top = parts[:5]
        if relevant:
            hit = len(set(top).intersection(relevant))
            recalls.append(hit / len(relevant))
            precisions.append(hit / 5)
            rr.append(next((1/i for i, p in enumerate(parts, 1) if p in relevant), 0))
        else:
            empty += not parts
        if kind == "exact":
            exact += bool(top and top[0] == relevant[0])
        if kind == "manufacturer":
            brand += bool(top and top[0] in relevant)
        bad = FORBIDDEN.get(query, set())
        if kind == "spec":
            spec += bool(top and top[0] in relevant and not bad.intersection(parts))
        if query == "62052RS":
            bad = {"6205-ZZ", "6206-2RS"}
            if mode != "legacy":
                assert rows and all(r["classification"] == "RELATED" for r in rows)
        if "sealed" in query:
            bad = {"6205-ZZ"}
        if "6205-2RS" in query:
            bad = {"6206-2RS"}
            gates += any(r["partNumber"] == "6205-ZZ" and r.get("approvalRequired")
                         and r.get("classification") == "POTENTIAL_FUNCTIONAL_ALTERNATIVE" for r in rows)
        leak += len(bad.intersection(parts))
        print(mode, query, "=>", top)
    print("SUMMARY", mode, "R/P/MRR", *(round(mean(x), 4) for x in (recalls, precisions, rr)),
          "exact brand spec gates empty leakage ranked", exact, brand, spec, gates, empty, leak, ranked,
          "mean p50 p95 ms", times(latencies))
    assert leak == 0
    if mode != "legacy":
        assert (exact, spec, gates, empty) == (6, 4, 2, 2)


if __name__ == "__main__":
    if not re.fullmatch(r"jdbc:postgresql://127\.0\.0\.1:\d+/search_test_[a-z0-9]+",
                        os.getenv("SPRING_DATASOURCE_URL", "")):
        raise SystemExit("Requires disposable local search_test_* database")
    print(httpx.get(AI+"/ready", trust_env=False).raise_for_status().json())
    with spring("rules") as client:
        seed(client)
        evaluate(client, "legacy")
        evaluate(client, "rules")
    with spring("hybrid") as client:
        client.post("/auth/login", json=dict(username="evalbuyer", password=PASSWORD)).raise_for_status()
        evaluate(client, "hybrid")
        process = next(psutil.Process(c.pid) for c in psutil.net_connections("tcp")
                       if c.laddr.port == 8001 and c.status == "LISTEN")
        process.cpu_percent()
        start = perf_counter()
        with ThreadPoolExecutor(2) as pool:
            runs = list(pool.map(lambda q: search(client, q), ["sealed bearing", "heat sensor"] * 15))
        print("CONCURRENT", times([r[2] for r in runs]), "elapsed", round(perf_counter()-start, 3),
              "cpu%", process.cpu_percent(), "RSS MiB", round(process.memory_info().rss/2**20, 1),
              "ranked", sum(r[1] == "RANKED" for r in runs))
        assert all(r[1] == "RANKED" for r in runs)
    with spring("down") as client:
        client.post("/auth/login", json=dict(username="evalbuyer", password=PASSWORD)).raise_for_status()
        runs = [search(client, "bearing 25 mm bore") for _ in range(10)]
        assert all(rows and state == "UNAVAILABLE" for rows, state, _ in runs)
        assert search(client, "6205-2RS")[0][0]["classification"] == "EXACT"
        print("DOWN", times([r[2] for r in runs]))
