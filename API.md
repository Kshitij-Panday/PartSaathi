# PartSaathi HTTP API

[Architecture](docs/architecture.md) · [Run locally](docs/setup.md) · [React client](frontend/src/services/apiClient.js)

Local base `http://localhost:8080`. Submitted API `https://partsaathi-api.onrender.com`. Examples use synthetic values for isolated development. Use the session's actual IDs. The delivery controller alone uses the `/api/deliveries` prefix.

## Session and workspace contract

- Send `X-PartSaathi: 1` on all application writes, including login, registration and POST search. Send JSON unless uploading multipart files. Browser clients must include credentials and use the configured frontend origin.
- Preserve the `PARTSAATHI_SESSION` cookie. `X-Workspace` selects a granted workspace. Omitting it selects the account's default. The optional `X-Account` username detects a session replaced by another tab. Neither header grants access.
- Credentials and sessions stay out of URLs. Never log passwords, invitations or cookies. A 401 can indicate a missing or changed session. A 403 can indicate missing headers, the wrong workspace or a resource outside the account's scope. Authentication responses may have no JSON body.
- Registration, invitation redemption and login share a per-process limit of 20 attempts per source IP per minute (429). Ordinary registration accepts a username of 3–32 ASCII letters, digits, dots, underscores or hyphens starting with a letter or digit. Passwords must be nonblank and 15–128 characters long.

| Endpoint | Request and result |
|---|---|
| `POST /auth/register` | `username` and `password`. Optional `email`, `mobile` and landing `role` (buyer by default or supplier). Starts a session. Invalid contacts return 400, conflicting normalized contacts or username 409. [Normalization](docs/registration-contacts.md#registration-and-privacy) |
| `POST /auth/login` | Username and password. Successful login replaces the existing session. |
| `POST /auth/technician-invitations/redeem` | Username, password and `invitation`. Requires the configured private invitation. Ordinary registration cannot create a technician. |
| `GET /auth/me` | Current user. Like successful registration and login, returns `username`, `role`, `sellerId` and `workspaces`. |
| `POST /auth/logout` | Invalidates the current session. |

## 1. Create an SOS

`POST /sos` in Buyer accepts `{"text":"Need SKF 6205-2RS"}`. The session supplies the buyer identity. An optional `buyer` must match it. Use the returned `id` for subsequent calls.

## 2. Read requests and feeds

- `GET /sos/{id}` returns the owner's view or a permitted supplier's own offer with zero buyer fee shown. Use `GET /sos/{id}/alternatives` for an assigned technician.
- `GET /sos/history` in Buyer supports Waiting, Quotes received and Accepted. `GET /sos/inbox` in Supplier supports Needs reply, Quoted, Declined, Accepted and Closed.
- Both lists accept optional `q` (up to 120 characters), `status` and positive `before`. Pages contain up to 12 `items` with `id`, `part`, `createdAt`, `status` and nullable `price`. Use `next` as the next `before` until null. Listing does not initiate dispatch.
- `GET /sos/{id}/technician` and `PUT /sos/{id}/technician` are buyer-owner operations. Assign a registered technician with `{"username":"reviewer"}` on an open request. An empty username revokes access. Assignments expire after 24 hours.

## 3. Reply as a dispatched supplier

`POST /sos/{id}/reply` accepts `{"seller":20,"yes":true,"price":670}` where `seller` must match the signed-in supplier. Decline with `{"seller":20,"yes":false,"price":0}`. Only eligible suppliers may respond while open.

## 4. Accept and track

`POST /sos/{id}/accept/{seller}` takes no body. Only the owning buyer can accept an eligible positive offer. On success the winner is fixed and reliability counters update. On a conflict, reload status before attempting any other action. The accepted inventory offer can include `reservedPart` with `number`, `description`, `manufacturer` and `category`. Use the winner's `reply.price` for the quoted amount.

`GET /api/deliveries/order/{id}` uses the SOS ID. Only the owning buyer or winning supplier can read a trip. Expect 200 with simulated progress, 204 when an authorized order has no simulation, or 403 for inaccessible orders. The [payment review](docs/registration-contacts.md#buyer-review) is client navigation. It has no payment or repeat-acceptance endpoint.

### Operational endpoints

- `GET /healthz` is public only under the Render profile. 200 means Spring is accepting requests, 503 means unready. No database query is performed.
- `GET /webhooks/whatsapp` and `POST /webhooks/whatsapp` use [Meta verification](docs/whatsapp.md) independently of browser sessions. Live messaging is off in the submitted demo.

## Shared Response Schema (`SosResponse`)

Create, status, reply and acceptance return `SosResponse` on success.

| Field | Type | Description |
|---|---|---|
| `id` | `integer` | SOS request ID |
| `part` | `string` | Parsed uppercase part identifier (e.g. `"6205-2RS"`, `"B-42 BELT"`, or stripped uppercase input) |
| `accepted` | `integer \| null` | Accepted seller ID, or `null` while the request is open |
| `seconds` | `integer` (long) | Whole seconds elapsed since request creation |
| `fee_percent` | `integer` | Buyer platform fee percentage (`2`, `5`, or `8`), serialized as `fee_percent` |
| `offers` | `array` | Currently unlocked wave offers (`OfferSummaryResponse[]`) |

Each offer includes the following fields.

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

## Input limits

The parsed SOS part can contain 120 characters. Inventory part numbers must fit 80 characters both after trimming and after normalization. Manufacturer names must fit 120 characters. Descriptions and decision notes must each fit 500. These limits count Unicode code points. Inventory prices must be finite and nonnegative.

The reply requires an explicit Yes or No decision. A Yes requires a finite positive quote. A No accepts zero or an omitted price. Invalid amounts or oversized fields return HTTP 400 with a `detail` message before the write.

## Error Format

Domain errors use `GlobalExceptionHandler`. Session and ownership checks can fail first.

| HTTP Status | Trigger | Response Body |
|---|---|---|
| `400 Bad Request` | Missing/invalid query param, malformed JSON, negative quantity/price, invalid category/decision, or invalid import file/selected invalid row | `{"detail": "<message>"}` |
| `404 Not Found` | Unknown buyer, seller, inventory item, match, import batch, or SOS request ID | `{"detail": "<message>"}` |
| `409 Conflict` | Blank part text, duplicate `(sellerId, normalizedPartNumber)`, closed request, unapproved/rejected alternative, insufficient stock, duplicate file upload without `acknowledgeDuplicateFile=true`, cancelled/in-flight batch, or invalid acceptance | `{"detail": "<message>"}` |

## 5. Inventory Management APIs (`InventoryController`)

> **Account access** — Inventory management requires a supplier session and matching supplier ID. See [account setup and HTTP headers](docs/astra/accounts.md). Buyer-facing search and alternative discovery endpoints mask `sellerName` as `"Seller <id>"`.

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

### 5.3 Search available inventory

The main React search uses `POST /inventory/search` with `{"query":"6205-2RS","manufacturer":"SKF","category":"BEARING"}`. Omit optional filters to broaden retrieval. The response contains `semanticStatus`, `identifiers`, `manufacturer`, `category` and `results`. Inspect classification, approval requirements, evidence and unknown specifications before acting. [Detailed search contract](docs/hybrid-search.md#http-contracts).

The legacy exact lookup remains available.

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

The buyer, an eligible supplier (own matches only) or the currently assigned technician may inspect matches. A missing or inaccessible request may return 403.
- **Method & URL:** `GET /sos/{id}/alternatives`
- **Status:** `200 OK` → `SosAlternativesResponse` (`sosId`, `requestedPart`, `accepted`, `matches[]` with `matchId`, `sellerId`, masked `sellerName` until accepted, `matchedPartNumber`, `manufacturer`, `description`, `specifications`, `classification`, `verificationStatus`, `approvalRequired`, `evidenceReference`, `specificationDifferences`, `requiredChecks`, `technicianDecision`, `decisionNotes`, `decidedAt`, `stockReserved`).
- **Errors:** `404 Not Found` (`"Request not found"`).

### 6.3 Record Technician Decision on SOS Alternative Match
- **Method & URL:** `POST /sos/{id}/matches/{matchId}/decision`
- **Status:** `200 OK` → `SosAlternativeMatchResponse`
- **Request Body (`TechnicianDecisionRequest`):** `{ "decision": "APPROVE" | "REJECT", "notes": string | null }`
- Only the currently assigned technician can decide an alternative on an open SOS. Approving unlocks that specific match for SOS dispatch and buyer acceptance; rejecting prevents dispatch and acceptance.
- **Errors:** `400 Bad Request`, `404 Not Found`, `409 Conflict` (request already accepted or match does not require approval).

---

## 7. Bulk Inventory Import APIs (`InventoryImportController`)

> **Supplier access** — All import endpoints require a signed-in supplier. The controller checks the requested seller ID against the session before the import service validates the seller and batch ownership. Uploads use cookies and the X-PartSaathi header like other writes. Let the browser set the multipart boundary. Preview and header-remapping operations never modify `inventory_items`.

The [paper register](docs/paper-register.md) uses the same preview and confirmation endpoints. It submits a generated CSV with reviewed rows and OCR evidence.

### 7.1 Upload & Preview CSV / Excel (`.xlsx`) Import
- **Method & URL:** `POST /inventory/import/preview`
- **Content-Type:** `multipart/form-data`
- **Form Fields:**
  - `sellerId` (`integer`, required)
  - `file` (`.csv` or `.xlsx`, max `5 MB`, max `5,000` data rows)
  - `columnMapping` (`string` JSON, optional — overrides auto-detected header mapping)
- **Preview Row Statuses (`previewStatus`):**
  - `VALID_NEW` — new normalized part number for this supplier
  - `CONFLICT_EXISTING_ACTIVE` — normalized part number already exists (`active = true`); snapshot returned in `existingItem`
  - `CONFLICT_EXISTING_INACTIVE` — normalized part number exists (`active = false`)
  - `DUPLICATE_IN_FILE` — repeated normalized part number within the same uploaded file
  - `NEEDS_REVIEW` — ambiguous Excel formatting (e.g., scientific notation, `.0` decimals, Excel-formatted date, or formula error)
  - `INVALID` — validation error (blank part number, negative/non-integer quantity, negative price, invalid category)
- **Duplicate File Detection:** Compares the uploaded file's SHA-256 digest (`fileSha256`) against previously `COMMITTED` batches for the same `sellerId`. When matched, sets `duplicateFileDetected: true`, `duplicateOfBatchId`, and `duplicateFileWarning`.

#### Example Response (`200 OK`)
```json
{
  "batchId": 12,
  "sellerId": 1,
  "sellerName": "Factory A",
  "fileName": "stock.csv",
  "fileType": "CSV",
  "fileSha256": "8d9f3a...",
  "status": "PENDING_CONFIRMATION",
  "duplicateFileDetected": false,
  "duplicateOfBatchId": null,
  "duplicateFileWarning": null,
  "detectedHeaders": ["SKU", "Item Name", "Make", "Stock", "Unit Price", "Category"],
  "columnMapping": {
    "partNumber": "SKU",
    "description": "Item Name",
    "manufacturer": "Make",
    "quantity": "Stock",
    "price": "Unit Price",
    "category": "Category"
  },
  "summary": {
    "totalRows": 3,
    "validNewCount": 1,
    "conflictCount": 1,
    "duplicateCount": 0,
    "invalidCount": 1,
    "insertedCount": 0,
    "updatedCount": 0,
    "skippedCount": 0,
    "failedCount": 0
  },
  "createdAt": "2026-12-17T15:50:00Z",
  "confirmedAt": null,
  "rows": [
    {
      "rowNumber": 1,
      "rawPartNumber": "6305-2rs",
      "normalizedPartNumber": "6305-2RS",
      "suggestedPartNumber": null,
      "manufacturer": "SKF",
      "description": "Deep groove bearing",
      "category": "BEARING",
      "quantity": 6,
      "price": 720.0,
      "specifications": {},
      "rawRowData": { "SKU": "6305-2rs", "Stock": "6" },
      "previewStatus": "VALID_NEW",
      "resolutionStatus": "PENDING",
      "errorMessage": null,
      "existingItem": null
    }
  ]
}
```

### 7.2 Re-Map Columns on Pending Batch
- **Method & URL:** `POST /inventory/import/{batchId}/preview-mapping`
- **Request Body (`RemapImportColumnsRequest`):**
```json
{
  "sellerId": 1,
  "columnMapping": {
    "partNumber": "ColA",
    "quantity": "ColB",
    "spec.bore": "BoreSize"
  }
}
```
- **Response (`200 OK`):** Updated `InventoryImportPreviewResponse` (still `PENDING_CONFIRMATION`; `inventory_items` untouched).

### 7.3 Confirm & Atomically Commit Selected Import Rows
- **Method & URL:** `POST /inventory/import/{batchId}/confirm`
- **Request Body (`ConfirmInventoryImportRequest`):**
```json
{
  "sellerId": 1,
  "conflictPolicy": "SKIP",
  "inactivePolicy": "SKIP",
  "updateMetadataOnConflict": false,
  "acknowledgeDuplicateFile": false,
  "selectedRowNumbers": [1, 2],
  "rowOverrides": [
    { "rowNumber": 2, "action": "ADD_TO_QUANTITY", "updateMetadata": false }
  ]
}
```
- **Rules:**
  - `conflictPolicy`: `SKIP` (default — never overwrites silently), `ADD_TO_QUANTITY` (increments `quantity` only by default, preserving existing `price`, `manufacturer`, `description`, `category`, and `specifications` unless `updateMetadataOnConflict` / `updateMetadata` is `true`), or `REPLACE_QUANTITY`.
  - `inactivePolicy`: `SKIP` (default) or `REACTIVATE_AND_UPDATE`.
  - `selectedRowNumbers`: optional subset of row numbers; invalid/duplicate/needs-review rows remain uncommitted (`NOT_IMPORTED`). Explicitly selecting an invalid/duplicate/needs-review row returns `400 Bad Request`.
  - **Duplicate File Safeguard:** If the file SHA-256 matches a prior `COMMITTED` batch for the same supplier, confirmation returns `409 Conflict` unless `acknowledgeDuplicateFile: true`.
  - **Idempotency & Concurrency:** Confirming an already-`COMMITTED` batch returns `200 OK` with its committed summary without re-applying quantities. Concurrent confirmations synchronize atomically via `PENDING_CONFIRMATION → COMMITTING`.

#### Example Response (`200 OK`)
```json
{
  "batchId": 12,
  "sellerId": 1,
  "fileName": "stock.csv",
  "fileSha256": "8d9f3a...",
  "status": "COMMITTED",
  "insertedCount": 1,
  "updatedCount": 1,
  "skippedCount": 0,
  "failedCount": 1,
  "confirmedAt": "2026-12-17T15:51:00Z",
  "rows": [
    {
      "rowNumber": 1,
      "rawPartNumber": "6305-2rs",
      "normalizedPartNumber": "6305-2RS",
      "previewStatus": "VALID_NEW",
      "resolutionStatus": "INSERTED",
      "errorMessage": null,
      "targetInventoryItemId": 14
    }
  ]
}
```

### 7.4 Cancel Pending Import Batch
- **Method & URL:** `POST /inventory/import/{batchId}/cancel?sellerId={sellerId}`
- **Status:** `200 OK` → `InventoryImportBatchSummaryResponse` (`status: "CANCELLED"`).

### 7.5 List Supplier Import History
- **Method & URL:** `GET /inventory/import/seller/{sellerId}`
- **Status:** `200 OK` → `InventoryImportBatchSummaryResponse[]` (ordered newest first).

### 7.6 Get Import Batch Details & Row Errors
- **Method & URL:** `GET /inventory/import/{batchId}?sellerId={sellerId}`
- **Status:** `200 OK` → `InventoryImportPreviewResponse` (includes full row statuses, raw row data, and error messages).
