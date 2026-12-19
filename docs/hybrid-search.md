# Hybrid part search

[Local setup and troubleshooting](../ai-service/README.md) · [Labelled benchmark](../ai-service/evaluate.py)

The submitted [Render configuration](render-deployment.md#sizing-and-ai-decision) disables the optional model. The demo’s unverified fit example shows rule-based retrieval. Benchmark figures below describe isolated local experiments.

## Request path

```text
React Part & Alternative Search ← reviewed single-label OCR or typed query
  → Spring session interceptor → InventoryController → PartSearchService
    → PartNumberExtractor + category and specification parsing
    → existing compatibility records + available PostgreSQL inventory
    → hard exclusions and explicit unknowns
    → related candidates only → optional loopback FastAPI → CPU MiniLM
    → Spring validates IDs and orders results within business priorities
  ← masked stock, recorded evidence, match reasons and ranking state
Buyer chooses exact part → existing SOS form → MatchingService → wave dispatch
  → per-SOS approval where required → OfferService → atomic reservation
```

The previous search used literal normalized input in two GET requests. It showed active, positive stock from multiple sellers plus recorded alternatives. It could not resolve a description like “sensor to measure heat.” Both GET contracts remain available. No new tables, indexes, columns, migrations, inventory copies or background indexing jobs were introduced. Reviewed CSV, XLSX and paper imports enter the same search as manual inventory after commit. Reading live data on each request avoids an embedding invalidation problem.

## Retrieval and safety

* The Java extractor and browser candidate extractor preserve multi-hyphen identifiers through the inventory limit of 80 characters. Previously a 20-character limit could discard the whole identifier and allow an inner code through. Existing nameplate segmentation and non-part exclusions still apply. Aliases such as Nippon Seiko → NSK and Schaeffler → FAG are query preferences. A separately selected manufacturer filter is strict. A literal supplier SKU is also checked. If only spaces or hyphens differ, the UI can suggest the stored spelling for review. For example, 62052RS can suggest 6205-2RS without certifying an exact match or enabling an SOS. The first identified code anchors comparisons, with recorded incompatibilities from any identified code excluded.
* For an extracted identifier with a four- or five-digit numeric base, unverified description candidates must share a requested base before ranking. A shared suffix such as 2RS, a category or a manufacturer alone cannot qualify a different size. For example, if 6206-2RS is unavailable, 6205-2RS stays out of results even though the seeded incompatibility is recorded only from 6205-2RS to 6206-2RS. An empty search can still start an SOS for the requested number. A bare 6205 can find 6205 variants for review. A general bearing description has no numeric restriction. Catalogue comparisons remain directional and retain their approval requirements.
* Only active rows with positive quantity qualify. PostgreSQL prioritizes exact and comparison IDs, then a search term and distance within the candidate query. The seed has five rows. The isolated benchmark adds 16. Access to the existing developer database for an aggregate count was unavailable. The pilot limits are 96 database rows and 32 returned supplier rows, with CPU batches of 16. Large catalogues, very common SKUs and unusual aliases can lose coverage at those caps. The database may still scan to find candidates. A larger representative benchmark is needed before changing indexing.
* JSONB remains a free-form string map. Examples of supported constraints include bearing bore, outer diameter, width, envelope in mm, closure and clearance, belt profile, inside length in inches, length and width in mm, motor kW, V, RPM and phase, sensor V, output, thread, type and detection distance, and valve pressure in bar. Only compare relevant category keys with understood units. A known mismatch removes the row. Missing or unrecognized values stay unknown. No general unit conversion, tolerance analysis or mechanical certification is performed. Free text can still describe an unsuitable part when a structured field is absent. Inspect the listing and engineering requirements.
* Priority is exact, verified equivalent, review-required alternative, then unverified related products. Exact or catalogue-backed searches suppress unrelated suggestions. The remaining priorities are fewer unknown requirements, matching manufacturer, optional description similarity, keyword overlap, existing seller credibility, distance and stable inventory ID. Quantity controls eligibility. Price has no role in safety. There is no arbitrary similarity threshold. A category, manufacturer or lexical signal is needed for related retrieval. Completely novel descriptions without any such signal can return nothing.
* An exact label confirms identifier equality only. Related items carry no approval or direct SOS action. The search page keeps the existing comparison and technician decision UI. For 6205-2RS, 6205-ZZ stays a potential functional alternative requiring approval on that SOS. A specified sealed closure excludes known metal shields. The catalogue excludes 6206-2RS for 6205-2RS. A ranking service cannot create a match, reclassify one, authorize dispatch, place an offer or decrement inventory.
* The SOS shortcut prefills a part number. It does not pin a supplier, filter or quotation. Review fits and manufacturer before accepting. Label OCR requires review, then pre-fills editable search text. A scan never submits a search or SOS. Supplier labels follow the existing Seller N convention.
* The ranker receives the query, temporary IDs and product text with selected product specification keys. It gets no session, seller identity fields, prices, quantities or database access. Product descriptions and buyer text are free-form. Keep personal data out of these fields. Identical descriptions are embedded once within a request. No cross-request inventory cache is used.

## HTTP contracts

### Spring

Authenticated `POST /inventory/search` uses the existing session and `X-PartSaathi: 1` header. The React client also sends the active account header. Query length is 1–256 characters with up to eight extracted identifiers. The optional manufacturer and category filters can be omitted. The category is an existing PartCategory name. For example

```json
{"query":"Siemens proximity sensor","manufacturer":"SIEMENS","category":"SENSOR"}
```

Example response shape for the isolated Siemens fixture, with the masked seller placeholder illustrating the existing naming convention

```json
{
  "semanticStatus":"RANKED",
  "identifiers":[],
  "manufacturer":"SIEMENS",
  "category":"SENSOR",
  "results":[{
    "partNumber":"3RG4012","manufacturer":"SIEMENS","description":"Inductive proximity detector",
    "quantity":2,"category":"SENSOR","price":null,"sellerName":"Seller N",
    "specifications":{"voltage":"24V","outputType":"PNP"},
    "classification":"RELATED","approvalRequired":false,"evidence":null,
    "matched":[],"unknown":[],"reason":"Manufacturer match"
  }]
}
```

RELATED indicates discovery only. The other returned labels are EXACT, VERIFIED_EQUIVALENT and POTENTIAL_FUNCTIONAL_ALTERNATIVE. Catalogue results include the stored comparison, checks and differences under evidence. Ranking states are RANKED, NOT_NEEDED, DISABLED or UNAVAILABLE. The last state returns the local rule ordering. An invalid search returns 400. Missing login returns 401. A missing non-simple POST header returns 403.

There are no changed Spring endpoint signatures. Existing `GET /inventory/search?partNumber=...` and `GET /inventory/alternatives?partNumber=...` remain available. The shared extractor correction also applies to SOS text.

### Local FastAPI

`GET /health` returns model, revision, state, load_ms and warm_ms. `GET /ready` returns 503 while loading or failed. `POST /rank` takes 1–32 unique IDs and product texts up to 512 characters, with a 256-character query and a 110,000-byte payload limit. An observed CPU example follows.

```json
{"query":"sensor to measure heat","candidates":[
  {"id":"c0","text":"ABB RTD308 Temperature probe SENSOR voltage 5V"},
  {"id":"c1","text":"OMRON E3Z100 Photoelectric sensor for conveyors voltage 12V"}
]}
```

```json
{"model":"sentence-transformers/all-MiniLM-L6-v2","results":[
  {"id":"c0","similarity":0.4779476523399353},
  {"id":"c1","similarity":0.3112003207206726}
]}
```

Only Spring merges these values. It checks model, response size, ID set, numeric type, finiteness and range. The connection timeout is 250 ms, the total call defaults to 1,500 ms and is clamped to 50–3,000 ms. There is no application retry. Python admits two simultaneous inference calls. Busy, unavailable, invalid and timed-out calls fall back without holding an inventory transaction or logging buyer text.

## Measured results

One local Windows run with PostgreSQL 18, Spring Boot, CPU MiniLM and 21 stock rows. The 29 hand-labelled cases cover literal and embedded codes, aliases, descriptions, categories, specifications, typos, abbreviations, missing dimensions, ambiguity, exclusions, review and no-result cases. Results are deduplicated by part number for metrics while the UI retains suppliers. The 27 nonempty cases use macro Recall@5, Precision@5 with a fixed denominator of five, and reciprocal rank of the first relevant item. The two empty cases are scored separately. Relevance includes review-only leads. The fixture set was used during development and is too small to establish field accuracy.

| Mode | Recall@5 | Precision@5 | MRR | Exact first | Make first | Spec correct | Review gate | Empty | Forbidden leaked |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Legacy GET pair | .1111 | .0296 | .1111 | 3/6 | 0/4 | 0/4 | 1/2 | 2/2 | 0 |
| Structured, AI disabled | 1.0000 | .3333 | .9537 | 6/6 | 4/4 | 4/4 | 2/2 | 2/2 | 0 |
| Hybrid | 1.0000 | .3333 | 1.0000 | 6/6 | 4/4 | 4/4 | 2/2 | 2/2 | 0 |

Spec correctness requires a relevant first result and no listed conflict. Leakage checks the explicit forbidden sets across every returned row, including review and related rows. No tested forbidden item was actionable. Results do not imply that every related item fits. Precision is low in part because most queries have fewer than five relevant labels.

The largest retrieval gain came from extraction and structured retrieval. MiniLM moved the temperature probe from fourth to first for “sensor to measure heat” and the photoelectric sensor from second to first for “sensor that uses light.” Final top-five recall and precision were unchanged between structured and hybrid. An earlier run ranked a shielded bearing for a sealed query and missed a labelled result in the top five. Filtering known shielded closures corrected that case. The improvement is specific to this development set.

| Local HTTP path | Queries | Mean ms | p50 ms | p95 ms |
|---|---:|---:|---:|---:|
| Legacy GET pair, sequential benchmark calls | 29 | 4.91 | 4.15 | 6.41 |
| Structured, disabled | 29 | 6.81 | 5.30 | 9.46 |
| Hybrid, 20 ranked and 9 bypassed | 29 | 28.13 | 23.02 | 77.61 |
| Hybrid, two concurrent clients | 30 | 31.85 | 36.76 | 41.93 |
| Unreachable model port | 10 | 19.99 | 9.03 | 81.16 |

These are end-to-end local API samples with nearest-rank percentiles, including the first query per mode. The old React page fetched both GETs concurrently, so legacy timings are not direct page latency. The first model initialization including Python library imports took 185.021 s with files already local. Warm-up took 18 ms. All 30 concurrent calls ranked in 0.481 s. Python consumed 348.7% process CPU during this short burst (roughly 3.49 logical cores) and held 479.6 MiB RSS at its end. Peak usage was not measured. All ten disconnected searches returned structured stock. An exact search also succeeded with the port down.

## Verification

Use the isolated database instructions in [WhatsApp](whatsapp.md) and [paper register](paper-register.md). Run the backend with `RUN_POSTGRES_TESTS=true` and `mvn -f backend/pom.xml "-Dtest=*Test,PostgresImportRollbackIT" "-Dverify.pg.rollback=true" clean package`. Run `node --test frontend/tests/*.test.js` and the Python tests in the [setup guide](../ai-service/README.md).

For full Edge coverage, build with `VITE_API=http://127.0.0.1:18441` and `VITE_APP_MODE=judge`. Run register.cjs and whatsapp.cjs sequentially with distinct disposable databases, a ready local ranker, `HYBRID_SEARCH_ENABLED=true`, `HYBRID_SEARCH_URL=http://127.0.0.1:8001`, `RUN_HYBRID=true`, `RUN_SEARCH_OCR=true`, `RUN_ACCOUNT_REGRESSION=true`, a generated technician invitation and a one-row TEST_XLSX fixture. The harness uses a local simulated WhatsApp provider. Keep port 18452 free for the disconnected test.
