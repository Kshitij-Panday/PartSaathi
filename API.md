# PartSaathi API Reference

Base URL (local default): `http://localhost:8080`

This document describes the exact currently implemented REST API in [SosController.java](./backend/src/main/java/sos/controller/SosController.java), its DTOs, service rules, and [GlobalExceptionHandler.java](./backend/src/main/java/sos/exception/GlobalExceptionHandler.java).

---

## Shared Response Schema (`SosResponse`)

All 4 endpoints return `SosResponse` on `200 OK`:

| Field | Type | Description |
|---|---|---|
| `id` | `integer` | Sequential SOS request ID (`1`, `2`, ...) |
| `part` | `string` | Parsed uppercase part identifier (e.g. `"6205-2RS"`, `"B-42 BELT"`, or stripped uppercase input) |
| `accepted` | `integer \| null` | Accepted seller ID, or `null` while the request is open |
| `seconds` | `integer` (long) | Whole seconds elapsed since request creation |
| `fee_percent` | `integer` | Buyer platform fee percentage (`2`, `5`, or `8`), serialized as `fee_percent` |
| `offers` | `array` | Currently unlocked wave offers (`OfferSummaryResponse[]`) |

Each item in `offers`:

| Field | Type | Description |
|---|---|---|
| `seller` | `integer` | Seller ID |
| `route` | `string` | Rescue route: `"exact"`, `"equivalent"`, or `"repair"` |
| `km` | `integer` | Distance in kilometres |
| `name` | `string` | Masked as `"Seller <id>"` until `accepted === seller`, when it reveals the real seller name (e.g. `"Factory A"`) |
| `credibility` | `number` (double) | Seller credibility score rounded to 2 decimal places (`0.00`–`1.00`) |
| `reply` | `object \| null` | `null` before reply, or `{ "yes": boolean, "price": number }` after reply |

---

## Business Rules Implemented in Backend

- **Wave Dispatch:** `WAVE_SIZE = 3`, `WAVE_SECONDS = 30`. Wave count = `(seconds / 30) + 1`. Wave 1 includes the highest-scoring seller from each available route (`exact`, `equivalent`, `repair`), followed by remaining candidates ordered by route priority and score (`credibility - 0.03 * km`).
- **Equivalent & Alternative Parts:** Stored in `part_compatibilities` (`PartCompatibilityRepository`). `VERIFIED_EQUIVALENT` records with supporting evidence dispatch via `"equivalent"` automatically; `POTENTIAL_FUNCTIONAL_ALTERNATIVE` records (e.g., `"6205-2RS"` -> `"6205-ZZ"`, which differ in closure `"Rubber contact seals"` vs `"Metal shields"`) remain held for technician review (`GET /sos/{id}/alternatives`) and are **not** dispatched until explicitly approved via `POST /sos/{id}/matches/{matchId}/decision`. `INCOMPATIBLE` records (e.g., `"6205-2RS"` -> `"6206-2RS"`) are never recommended.
- **Atomic Stock Reservation:** Inventory-backed matches atomically decrement `quantity` by `1` at `POST /sos/{id}/accept/{seller}` (using conditional DB updates), rolling back with `409 Conflict` if stock is exhausted or inactive. `"repair"` matches do not deduct inventory.
- **Credibility Formula (`CredibilityService`):**
  - `reliability = (helped + 2.0) / (asked + 4)`
  - `give = Math.min(1, (helped + 1.0) / (taken + 1))`
  - `credibility = Math.round((0.7 * reliability + 0.3 * give) * 100) / 100.0`
- **Platform Fee (`fee_percent`):** Computed for the buyer: `credibility >= 0.7` -> `2%`, `>= 0.45` -> `5%`, else `8%`.
- **Seeded Sample Sellers (`SellerDataSeeder` / `InMemorySellerRepository`):**
  1. `Factory A` (`factory`, `2` km, stock: `["6205-2RS"]`, initial credibility `0.84`)
  2. `Dealer B` (`dealer`, `4` km, stock: `["6205-2RS", "B-42 BELT"]`, initial credibility `0.84`)
  3. `Factory C` (`factory`, `1` km, stock: `["6205-2RS"]`, initial credibility `0.24`, default buyer when `buyer` is omitted -> `fee_percent: 8`)
  4. `Repair D` (`repair`, `3` km, stock: `[]`, initial credibility `0.79`)
  5. `Factory E` (`factory`, `6` km, stock: `["6205-ZZ"]`, initial credibility `0.65`)

---

## Input limits

The parsed SOS part can contain 120 characters. Inventory part numbers must fit 80 characters both after trimming and after normalization. Manufacturer names must fit 120 characters. Descriptions and decision notes must each fit 500. These limits count Unicode code points. Inventory prices must be finite and nonnegative.

The reply requires an explicit Yes or No decision. A Yes requires a finite positive quote. A No accepts zero or an omitted price. Invalid amounts or oversized fields return HTTP 400 with a `detail` message before the write.

## Error Format

Domain errors are mapped by `GlobalExceptionHandler`:

| HTTP Status | Trigger | Response Body |
|---|---|---|
| `400 Bad Request` | Missing/invalid query param, malformed JSON, negative quantity/price, invalid category or decision | `{"detail": "<message>"}` |
| `404 Not Found` | Unknown buyer, seller, inventory item, match, or SOS request ID | `{"detail": "<message>"}` |
| `409 Conflict` | Blank part text, duplicate `(sellerId, normalizedPartNumber)`, closed request, unapproved/rejected alternative, insufficient stock, unpinged seller, or invalid acceptance | `{"detail": "<message>"}` |

---

## 1. Create SOS Request

- **Method & URL:** `POST /sos`
- **Purpose:** Parse part text, match and rank sellers across routes, persist the SOS request in PostgreSQL, and return wave 1 offers.
- **Required Headers:** `Content-Type: application/json`
- **Path Parameters:** None
- **Request Body (`CreateSosRequest`):**
  - `text` (`string`, required, non-blank)
  - `buyer` (`integer | null`, optional — defaults to `3` when `null` or omitted)
- **Validation Rules:**
  - `text == null || text.isBlank()` -> `409 Conflict` `{"detail":"Enter a part"}`
  - `buyer` ID does not exist in `SellerRepository` -> `404 Not Found` `{"detail":"Unknown buyer"}`

### Example Request
```json
{
  "text": "need bearing 6205-2RS urgently"
}
```

### Example Response (`200 OK`)
```json
{
  "id": 1,
  "part": "6205-2RS",
  "accepted": null,
  "seconds": 0,
  "fee_percent": 8,
  "offers": [
    {
      "seller": 1,
      "route": "exact",
      "km": 2,
      "name": "Seller 1",
      "credibility": 0.84,
      "reply": null
    },
    {
      "seller": 5,
      "route": "equivalent",
      "km": 6,
      "name": "Seller 5",
      "credibility": 0.65,
      "reply": null
    },
    {
      "seller": 4,
      "route": "repair",
      "km": 3,
      "name": "Seller 4",
      "credibility": 0.79,
      "reply": null
    }
  ]
}
```

### Error Responses
- `409 Conflict`: `{"detail":"Enter a part"}`
- `404 Not Found`: `{"detail":"Unknown buyer"}`

### Windows PowerShell (`curl.exe`)
```powershell
curl.exe --% -s -X POST http://localhost:8080/sos -H "Content-Type: application/json" -d "{\"text\":\"need bearing 6205-2RS urgently\"}"
```

---

## 2. Get SOS Request Status

- **Method & URL:** `GET /sos/{id}`
- **Purpose:** Retrieve current SOS status, elapsed `seconds`, and all offers unlocked by the elapsed wave window.
- **Required Headers:** None
- **Path Parameters:**
  - `id` (`integer`, required) — SOS request ID
- **Request Body:** None

### Example Response (`200 OK`)
```json
{
  "id": 1,
  "part": "6205-2RS",
  "accepted": null,
  "seconds": 12,
  "fee_percent": 8,
  "offers": [
    {
      "seller": 1,
      "route": "exact",
      "km": 2,
      "name": "Seller 1",
      "credibility": 0.84,
      "reply": null
    },
    {
      "seller": 5,
      "route": "equivalent",
      "km": 6,
      "name": "Seller 5",
      "credibility": 0.65,
      "reply": null
    },
    {
      "seller": 4,
      "route": "repair",
      "km": 3,
      "name": "Seller 4",
      "credibility": 0.79,
      "reply": null
    }
  ]
}
```

### Error Responses
- `404 Not Found`: `{"detail":"Request not found"}`

### Windows PowerShell (`curl.exe`)
```powershell
curl.exe -s http://localhost:8080/sos/1
```

---

## 3. Submit Seller Reply

- **Method & URL:** `POST /sos/{id}/reply`
- **Purpose:** Record or overwrite a pinged seller's `yes`/`no` response and quoted price for an open SOS request.
- **Required Headers:** `Content-Type: application/json`
- **Path Parameters:**
  - `id` (`integer`, required) — SOS request ID
- **Request Body (`SellerReplyRequest`):**
  - `seller` (`integer`, required) — ID of a seller already pinged in the active wave(s)
  - `yes` (`boolean`, required) — `true` if the seller can supply, `false` to decline
  - `price` (`number`, required for Yes, defaults to zero for No) — Finite positive amount for a Yes reply. A No reply uses zero.
- **Validation Rules:**
  - Request `id` does not exist -> `404 Not Found` `{"detail":"Request not found"}`
  - Request already has `accepted != null`, or `seller` is not in the currently pinged wave slice -> `409 Conflict` `{"detail":"Request closed or seller not pinged"}`

### Example Request (`Yes`)
```json
{
  "seller": 1,
  "yes": true,
  "price": 450
}
```

### Example Request (`No`)
```json
{
  "seller": 4,
  "yes": false,
  "price": 0
}
```

### Example Response (`200 OK`)
```json
{
  "id": 1,
  "part": "6205-2RS",
  "accepted": null,
  "seconds": 20,
  "fee_percent": 8,
  "offers": [
    {
      "seller": 1,
      "route": "exact",
      "km": 2,
      "name": "Seller 1",
      "credibility": 0.84,
      "reply": {
        "yes": true,
        "price": 450.0
      }
    },
    {
      "seller": 5,
      "route": "equivalent",
      "km": 6,
      "name": "Seller 5",
      "credibility": 0.65,
      "reply": null
    },
    {
      "seller": 4,
      "route": "repair",
      "km": 3,
      "name": "Seller 4",
      "credibility": 0.79,
      "reply": null
    }
  ]
}
```

### Error Responses
- `404 Not Found`: `{"detail":"Request not found"}`
- `409 Conflict`: `{"detail":"Request closed or seller not pinged"}`

### Windows PowerShell (`curl.exe`)
```powershell
curl.exe --% -s -X POST http://localhost:8080/sos/1/reply -H "Content-Type: application/json" -d "{\"seller\":1,\"yes\":true,\"price\":450}"
```

---

## 4. Accept Seller Offer

- **Method & URL:** `POST /sos/{id}/accept/{seller}`
- **Purpose:** Accept a seller's `yes` offer, close the request (`accepted = seller`), reveal the accepted seller's real `name`, and update credibility counters (`asked++` for all pinged sellers, `helped++` for the accepted seller, `taken++` for the buyer).
- **Required Headers:** None
- **Path Parameters:**
  - `id` (`integer`, required) — SOS request ID
  - `seller` (`integer`, required) — Seller ID with an open `yes: true` reply
- **Request Body:** None
- **Validation Rules:**
  - Request `id` does not exist -> `404 Not Found` `{"detail":"Request not found"}`
  - Request already accepted, or no reply from `seller`, or `reply.yes == false` -> `409 Conflict` `{"detail":"No open offer"}`

### Example Response (`200 OK`)
```json
{
  "id": 1,
  "part": "6205-2RS",
  "accepted": 1,
  "seconds": 20,
  "fee_percent": 8,
  "offers": [
    {
      "seller": 1,
      "route": "exact",
      "km": 2,
      "name": "Factory A",
      "credibility": 0.85,
      "reply": {
        "yes": true,
        "price": 450.0
      }
    },
    {
      "seller": 5,
      "route": "equivalent",
      "km": 6,
      "name": "Seller 5",
      "credibility": 0.58,
      "reply": null
    },
    {
      "seller": 4,
      "route": "repair",
      "km": 3,
      "name": "Seller 4",
      "credibility": 0.75,
      "reply": null
    }
  ]
}
```

### Error Responses
- `404 Not Found`: `{"detail":"Request not found"}`
- `409 Conflict`: `{"detail":"No open offer"}`

### Windows PowerShell (`curl.exe`)
```powershell
curl.exe -s -X POST http://localhost:8080/sos/1/accept/1
```

---

## 5. Inventory Management APIs (`InventoryController`)

> **Demo Access Note:** Seller selection on inventory management endpoints is demonstration functionality until supplier authentication is implemented. Buyer-facing search and alternative discovery endpoints mask `sellerName` as `"Seller <id>"`.

### 5.1 Create Inventory Item
- **Method & URL:** `POST /inventory`
- **Status:** `201 Created`
- **Request Body (`CreateInventoryRequest`):**
  - `sellerId` (`integer`, required, `> 0`)
  - `partNumber` (`string`, required, non-blank; normalized with `trim`, collapsed whitespace, and uppercase)
  - `manufacturer` (`string | null`, optional)
  - `description` (`string | null`, optional)
  - `category` (`string`, optional — `BEARING`, `BELT`, `MOTOR`, `SENSOR`, `VALVE`, `OTHER`; defaults to `OTHER`)
  - `quantity` (`integer`, required, `>= 0`)
  - `price` (`number | null`, optional, `>= 0` when provided)
  - `specifications` (`object<string, string>`, optional)
- **Errors:** `400 Bad Request` (validation), `404 Not Found` (`"Seller not found"`), `409 Conflict` (duplicate active or inactive item for `(sellerId, normalizedPartNumber)`).

### 5.2 List Seller Inventory
- **Method & URL:** `GET /inventory/seller/{sellerId}?includeInactive=false`
- **Status:** `200 OK` → `InventoryItemResponse[]`
- **Errors:** `404 Not Found` (`"Seller not found"`).

### 5.3 Search Available Inventory
- **Method & URL:** `GET /inventory/search?partNumber={partNumber}`
- **Status:** `200 OK` → `InventoryItemResponse[]` (only `active = true` and `quantity > 0`; `sellerName` is masked as `"Seller <sellerId>"`).
- **Errors:** `400 Bad Request` (blank or missing `partNumber`).

### 5.4 Get Inventory Item by ID
- **Method & URL:** `GET /inventory/{id}`
- **Status:** `200 OK` → `InventoryItemResponse`
- **Errors:** `404 Not Found` (`"Inventory item not found"`).

### 5.5 Partially Update / Reactivate Inventory Item
- **Method & URL:** `PATCH /inventory/{id}`
- **Status:** `200 OK` → `InventoryItemResponse`
- **Request Body (`UpdateInventoryRequest`):** Any subset of `partNumber`, `manufacturer`, `description`, `category`, `quantity`, `price`, `specifications`, `active` (`active: true` reactivates a soft-deleted record).
- **Errors:** `400 Bad Request`, `404 Not Found`, `409 Conflict` (duplicate normalized part number).

### 5.6 Soft-Delete Inventory Item
- **Method & URL:** `DELETE /inventory/{id}`
- **Status:** `200 OK` → `InventoryItemResponse` (`active: false`, `stockStatus: "INACTIVE"`). Retains historical record in PostgreSQL.
- **Errors:** `404 Not Found`.

---

## 6. Alternative Discovery & Technician Decision APIs

### 6.1 Discover Alternative Inventory for a Part
- **Method & URL:** `GET /inventory/alternatives?partNumber={partNumber}`
- **Status:** `200 OK` → `InventoryAlternativesResponse` (`requestedPart`, `alternatives[]` with `partNumber`, `category`, `classification`, `verificationStatus`, `approvalRequired`, `evidenceReference`, `specificationDifferences[]`, `requiredChecks[]`, and masked `availableInventory[]`).
- **Rules:** Excludes `INCOMPATIBLE` entries, inactive inventory, and zero-stock inventory.

### 6.2 Get SOS Alternative Matches for Technician Review
- **Method & URL:** `GET /sos/{id}/alternatives`
- **Status:** `200 OK` → `SosAlternativesResponse` (`sosId`, `requestedPart`, `accepted`, `matches[]` with `matchId`, `sellerId`, masked `sellerName` until accepted, `matchedPartNumber`, `manufacturer`, `description`, `specifications`, `classification`, `verificationStatus`, `approvalRequired`, `evidenceReference`, `specificationDifferences`, `requiredChecks`, `technicianDecision`, `decisionNotes`, `decidedAt`, `stockReserved`).
- **Errors:** `404 Not Found` (`"Request not found"`).

### 6.3 Record Technician Decision on SOS Alternative Match
- **Method & URL:** `POST /sos/{id}/matches/{matchId}/decision`
- **Status:** `200 OK` → `SosAlternativeMatchResponse`
- **Request Body (`TechnicianDecisionRequest`):** `{ "decision": "APPROVE" | "REJECT", "notes": string | null }`
- **Note:** Demonstration technician workflow until user authentication is implemented. Approving unlocks that specific match for SOS dispatch and buyer acceptance; rejecting prevents dispatch and acceptance.
- **Errors:** `400 Bad Request`, `404 Not Found`, `409 Conflict` (request already accepted or match does not require approval).
