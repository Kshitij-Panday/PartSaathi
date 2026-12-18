# PartSaathi

**Industrial Spare Parts Discovery and Emergency Procurement Platform**

PartSaathi helps manufacturing plants and workshops resolve sudden production-line stoppages caused by missing spare parts (bearings, belts, sensors, valves). When a critical line goes down, nearby factories, dealers, and repair shops often already have the part or an acceptable equivalent—PartSaathi discovers those local sources in timed waves and coordinates rapid offer confirmation.

---

## Problem Statement

When an industrial machine stops due to a failed spare part, every minute of downtime is expensive. Nearby factories, local dealers, and repair shops frequently stock the exact part or a workable substitute, but technicians have no fast, structured way to broadcast the urgent need, evaluate alternatives, or verify supplier reliability.

## Proposed Solution

PartSaathi provides a focused emergency procurement workflow:

1. **Emergency SOS Broadcast:** A buyer submits a part description or code.
2. **Three Parallel Rescue Routes:** Matching prioritizes **exact part**, **approved equivalent part**, and **repair shop** options.
3. **Wave-Based Dispatch:** Sellers are pinged in waves of 3 (widening every 30 seconds) rather than spamming everyone at once.
4. **Credibility & Fee Scoring:** Seller reliability (response rate + give-vs-take balance) influences ranking and buyer platform fee tiers (`2%`, `5%`, or `8%`), rewarding helpful participants without ever blocking anyone.
5. **Identity Protection Until Acceptance:** Seller names remain masked (`Seller 1`, `Seller 5`, etc.) until the buyer accepts an offer.

---

## Currently Implemented Features

- **Backend REST API:**
  - **SOS Workflow (4 Original Endpoints):** Create SOS request (`POST /sos`), poll/retrieve live SOS status (`GET /sos/{id}`), submit seller Yes/No quotes (`POST /sos/{id}/reply`), and accept offers atomically with 1-unit stock reservation (`POST /sos/{id}/accept/{seller}`).
  - **Inventory Management (6 Endpoints):** Create (`POST /inventory`), list by demo seller (`GET /inventory/seller/{sellerId}`), search active available stock (`GET /inventory/search`), retrieve by ID (`GET /inventory/{id}`), partial update/reactivate (`PATCH /inventory/{id}`), and soft-delete (`DELETE /inventory/{id}`).
  - **Alternative Discovery & Technician Review (3 Endpoints):** Discover compatible parts and specification differences (`GET /inventory/alternatives`), inspect SOS alternative matches (`GET /sos/{id}/alternatives`), and approve/reject potential alternatives per SOS (`POST /sos/{id}/matches/{matchId}/decision`).
- **Layered Spring Boot Backend:** Clean separation across Controller, Service, Repository (`sos.repository.jpa` for PostgreSQL 18 with `jsonb` specifications and `sos.repository.memory` under `@Profile("memory")`), Model, DTO, Configuration, and Global Exception Handling layers.
- **Persistent Compatibility Catalogue & Demo Seed Dataset:** 5 pre-seeded sample sellers (`Factory A`, `Dealer B`, `Factory C`, `Repair D`, `Factory E`), category-agnostic inventory with JSONB technical specifications, and `part_compatibilities` records (`6205-2RS` -> `6205-ZZ` seeded as `POTENTIAL_FUNCTIONAL_ALTERNATIVE` requiring technician approval; `6205-2RS` -> `6206-2RS` seeded as `INCOMPATIBLE`).
- **PartSaathi React SaaS Frontend:**
  - **Overview Dashboard:** Current session summary, accepted seller highlight, quick navigation, and workflow overview.
  - **Raise Emergency SOS:** Requirement input, example chips, validation, duplicate-submission prevention.
  - **Active SOS Workspace:** Wave countdown (`30s` window), rescue-route-coded offer cards, auto-polling every 3s, confirmation modal before accepting, and inline **Alternative Recommendations & Technician Review** (`Approve` / `Reject`).
  - **Inventory Management:** Demo supplier selector (`Demo / Development Only`), summary KPI cards, Add/Edit form with JSONB specs editor, stock status badges, soft-delete confirmation, and reactivation.
  - **Part & Alternative Search:** Exact available stock search (masked supplier names), alternative specification-difference comparison table, required technical checks, and SOS technician decision loader.
  - **Demo Seller Console:** Clearly labeled demonstration screen to load any SOS by ID and submit Yes/No quotes.
  - **API Testing Console:** Interactive test panels for the 4 SOS endpoints with HTTP status and raw JSON inspection.

---

## Technology Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot `3.5.6`, Maven (`spring-boot-starter-web`, `spring-boot-starter-data-jpa`) |
| Storage (Default) | PostgreSQL 16 + Spring Data JPA / Hibernate (`sos.repository.jpa`), with optional `memory` profile (`sos.repository.memory`) |
| Frontend | React `18.3.1`, Vite `5.4.11`, JavaScript, modular CSS |
| Containerization | Docker (multi-stage Maven + Eclipse Temurin 21 JRE in `backend/Dockerfile`, local PostgreSQL via `docker-compose.yml`) |

---

## System Architecture

```mermaid
flowchart TD
    A["React Frontend (Vite, Port 5173)"] -->|"HTTP / JSON (CORS via FRONTEND_URL)"| B["Spring Boot Controllers (sos.controller)"]
    B --> C["Service Layer (sos.service + Agents)"]
    C --> D["Repository Interfaces (sos.repository)"]
    D --> E["PostgreSQL + Spring Data JPA (sos.repository.jpa)"]
    D -.->|"Optional --spring.profiles.active=memory"| F["In-Memory Storage (sos.repository.memory)"]
```

> **Storage Note:** By default, PartSaathi persists all sellers, inventory items, SOS requests, matches, offers, and wave dispatch states in PostgreSQL (`partsaathi` database). For PostgreSQL-free testing, activate the `memory` profile (`--spring.profiles.active=memory`), which explicitly excludes DataSource/JPA auto-configuration in `application-memory.properties`.

---

## Backend Architecture & Package Structure

Root Java package: `sos` (`backend/src/main/java/sos/`)

```text
docker-compose.yml                  # Local PostgreSQL 16 service with persistent volume & healthcheck
.env.example                        # Safe environment variable template (copy to .env)
backend/
  Dockerfile
  pom.xml
  src/main/resources/
    application.properties          # PORT, PostgreSQL DataSource & Hibernate ddl-auto config
    application-memory.properties   # Excludes DataSource/JPA auto-config for "memory" profile
  src/main/java/sos/
    App.java                        # Spring Boot entry point (@SpringBootApplication)
    Agents.java                     # @Component regex part parser (P3 integration boundary)
    controller/
      SosController.java            # Core 4 SOS REST endpoints
      SosAlternativeController.java # Per-SOS alternative matches & technician decision endpoints
      InventoryController.java      # Persistent inventory CRUD, search & alternative discovery
    service/
      SosService.java               # Orchestrates SOS lifecycle & builds SosResponse (@Transactional)
      MatchingService.java          # Inventory & compatibility-backed matching + 30s wave slicing
      OfferService.java             # Seller reply, technician-approval check & atomic stock reservation
      InventoryService.java         # Inventory CRUD, normalization, validation & soft-delete
      AlternativeDiscoveryService.java # Alternative comparison & per-SOS technician decisions
      CredibilityService.java       # Credibility score & platform fee tier calculations
    repository/
      SellerRepository.java         # Storage-agnostic seller repository interface
      SosRequestRepository.java     # Storage-agnostic SOS request repository interface
      OfferRepository.java          # Storage-agnostic offer repository interface
      RequestSellerRepository.java  # Storage-agnostic wave dispatch status contract
      InventoryRepository.java      # Storage-agnostic inventory CRUD & atomic reservation contract
      PartCompatibilityRepository.java # Storage-agnostic compatibility catalogue contract
      SosMatchRepository.java       # Storage-agnostic match inspection & decision contract
      jpa/
        JpaConfig.java              # @Profile("!memory") JPA repository & entity scan config
        SellerDataSeeder.java       # Idempotent seeder for demo sellers, metadata & compatibilities
        JpaSellerRepository.java    # PostgreSQL/JPA adapter for SellerRepository
        JpaSosRequestRepository.java# PostgreSQL/JPA adapter for SosRequestRepository
        JpaOfferRepository.java     # PostgreSQL/JPA adapter for OfferRepository
        JpaRequestSellerRepository.java # PostgreSQL/JPA adapter for RequestSellerRepository
        JpaInventoryRepository.java # PostgreSQL/JPA adapter for InventoryRepository
        JpaPartCompatibilityRepository.java # PostgreSQL/JPA adapter for PartCompatibilityRepository
        JpaSosMatchRepository.java  # PostgreSQL/JPA adapter for SosMatchRepository
        entity/                     # Persistent JPA entities (sellers, inventory_items, part_compatibilities, sos_requests, sos_matches, offers, request_sellers)
      memory/                       # @Profile("memory") in-memory repositories (runs without PostgreSQL)
        InMemorySellerRepository.java
        InMemorySosRequestRepository.java
        InMemoryOfferRepository.java
        InMemoryRequestSellerRepository.java
        InMemoryInventoryRepository.java
        InMemoryPartCompatibilityRepository.java
        InMemorySosMatchRepository.java
    model/
      Seller.java                   # Seller domain model
      SosRequest.java               # SOS request domain model & ranked match queue
      Offer.java                    # Seller reply record (requestId, sellerId, yes, price)
      Match.java                    # Candidate match record (sellerId, route, score)
    dto/
      request/
        CreateSosRequest.java       # { text, buyer }
        SellerReplyRequest.java     # { seller, yes, price }
      response/
        SosResponse.java            # { id, part, accepted, seconds, fee_percent, offers }
        OfferSummaryResponse.java   # { seller, route, km, name, credibility, reply }
        OfferReplyResponse.java     # { yes, price }
        ErrorResponse.java          # { detail }
    config/
      WebConfig.java                # CORS mapping using FRONTEND_URL
    exception/
      GlobalExceptionHandler.java   # Maps NoSuchElementException -> 404, IllegalStateException -> 409
```

### Layer Responsibilities
- **Controller Layer (`sos.controller`):** Accepts HTTP requests, validates incoming fields (`text` non-blank), delegates to `SosService`, and returns DTO responses without business logic.
- **Service Layer (`sos.service`):** Contains all matching, wave timing, credibility scoring, fee tiering, offer validation, transactional boundaries (`@Transactional`), and workflow orchestration, remaining independent of JPA and `EntityManager`.
- **Repository Layer (`sos.repository`, `sos.repository.jpa`, `sos.repository.memory`):** Exposes storage-agnostic interfaces backed by PostgreSQL/Spring Data JPA adapters by default, or in-memory adapters under `--spring.profiles.active=memory`.
- **Model Layer (`sos.model`):** Core domain entities and value records.
- **DTO Layer (`sos.dto`):** Separates external JSON contracts from internal domain objects.
- **Configuration Layer (`sos.config`):** Configures CORS allowed origins from environment configuration.
- **Exception Handling Layer (`sos.exception`):** Translates domain exceptions into consistent JSON error payloads (`{"detail": "..."}`).

---

## Frontend Architecture & Folder Structure

See [FRONTEND_GUIDE.md](./FRONTEND_GUIDE.md) for full component and developer documentation.

```text
frontend/
  index.html
  package.json
  vite.config.js
  src/
    App.jsx                         # Screen navigation & shared useSos state wiring
    main.jsx                        # React root & CSS layer imports
    services/
      apiClient.js                  # Centralized fetch wrapper (VITE_API) & ApiError
      sosApi.js                     # Endpoints & response validation for the 4 SOS APIs
      inventoryApi.js               # Endpoints for inventory CRUD, search, alternatives & technician decisions
    hooks/
      useSos.js                     # Session state, 3s active polling, duplicate-submit guard
    components/
      layout/                       # AppLayout, Sidebar, Topbar
      common/                       # Button, StatusBadge, ErrorMessage, ConfirmDialog, etc.
      inventory/                    # InventoryCard, InventoryTable, InventoryForm, InventorySearch, AlternativeComparison, StockStatusBadge
      sos/                          # SosForm, SosRequestCard, RequestTimeline, OfferList, OfferCard
      seller/                       # SellerConsole, SellerReplyCard (Demo)
    pages/                          # Dashboard, NewSos, ActiveRequest, InventoryPage, InventorySearchPage, SellerConsolePage, ApiTesting
    styles/                         # variables.css, global.css, layout.css, components.css
```

---

## Current API Capabilities

Full request/response contracts and PowerShell `curl.exe` examples are documented in [API.md](./API.md).

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/sos` | Create an SOS request and return wave 1 matched offers |
| `GET` | `/sos/{id}` | Retrieve live SOS status, elapsed seconds, and unlocked wave offers |
| `POST` | `/sos/{id}/reply` | Submit a pinged seller's `yes`/`no` response and price |
| `POST` | `/sos/{id}/accept/{seller}` | Accept a seller's `yes` offer, reserve 1 unit atomically, reveal name, and update credibility |
| `POST` | `/inventory` | Create a persistent seller inventory record |
| `GET` | `/inventory/seller/{sellerId}` | List a seller's inventory (`?includeInactive=false`) |
| `GET` | `/inventory/search` | Search active, in-stock inventory by normalized `partNumber` (masked suppliers) |
| `GET` | `/inventory/alternatives` | Discover compatible alternatives, specification differences & masked stock |
| `GET` | `/inventory/{id}` | Retrieve a single inventory item by ID |
| `PATCH` | `/inventory/{id}` | Partially update or reactivate (`active: true`) an inventory item |
| `DELETE` | `/inventory/{id}` | Soft-delete an inventory item (`active = false`) |
| `GET` | `/sos/{id}/alternatives` | Inspect alternative matches & specification differences for an SOS request |
| `POST` | `/sos/{id}/matches/{matchId}/decision` | Record demo technician `APPROVE` / `REJECT` decision for a potential alternative |

---

## Local Installation & Running (Windows)

### Prerequisites
Check installed tools in PowerShell:
```powershell
java -version    # Expected: Java 21
mvn -version     # Expected: Apache Maven 3.9+
node -v          # Expected: Node.js 18+ (LTS)
npm -v           # Expected: npm
git --version    # Expected: Git
```

### Start Local PostgreSQL (Docker Desktop)
Copy `.env.example` to `.env` (never commit `.env` with real secrets), then start PostgreSQL from the repository root:
```powershell
Copy-Item .env.example .env
docker compose up -d postgres
```

Useful PostgreSQL container commands:
```powershell
docker compose logs postgres   # View PostgreSQL startup and query logs
docker compose down            # Stop container while preserving data volume
```

> **Important:** Do **not** run `docker compose down -v` when normal development data should be retained, because `-v` removes the persistent Docker volume (`partsaathi_pgdata`).

### Run Backend (Terminal 1)
With PostgreSQL running (default JPA profile):
```powershell
cd backend
mvn clean compile
mvn spring-boot:run
```
Or, to run without PostgreSQL using the temporary in-memory profile:
```powershell
cd backend
mvn spring-boot:run "-Dspring-boot.run.profiles=memory"
```
Backend starts at `http://localhost:8080`.

#### Schema Management Note
- Local development defaults to `spring.jpa.hibernate.ddl-auto=${SPRING_JPA_DDL_AUTO:update}`. The Render profile requires an initialized database and validates it on startup.
- `ddl-auto=update` is **not** a replacement for versioned database migrations (e.g., Flyway or Liquibase) for long-term schema evolution.
- Set `SPRING_JPA_DDL_AUTO=validate` in production **only after** the production schema has been initialized.

### Run Frontend (Terminal 2)
```powershell
cd frontend
npm install
npm run dev
```
Frontend starts at `http://localhost:5173`.

### Production Frontend Build (Judge / Presentation Mode)
```powershell
cd frontend
$env:VITE_APP_MODE="judge"
$env:VITE_API="https://your-backend-domain.example.com"
npm run build
```

---

## Environment Variables

| Variable | Side | Default | Purpose |
|---|---|---|---|
| `POSTGRES_DB` | Docker / DB | `partsaathi` | PostgreSQL database name in `docker-compose.yml` |
| `POSTGRES_USER` | Docker / DB | `partsaathi` | PostgreSQL username in `docker-compose.yml` |
| `POSTGRES_PASSWORD` | Docker / DB | `change_me_local` | PostgreSQL password (override in `.env`; never commit secrets) |
| `POSTGRES_PORT` | Docker / DB | `5432` | Host port mapped to PostgreSQL container port `5432` |
| `SPRING_DATASOURCE_URL` | Backend | `jdbc:postgresql://localhost:5432/partsaathi` | JDBC URL for PostgreSQL (`application.properties`) |
| `SPRING_DATASOURCE_USERNAME` | Backend | `partsaathi` | Database username (`application.properties`) |
| `SPRING_DATASOURCE_PASSWORD` | Backend | `change_me_local` | Database password (`application.properties`) |
| `SPRING_JPA_DDL_AUTO` | Backend | `update` | Hibernate schema mode (`update` for dev/initial setup; `validate` after prod schema init) |
| `PORT` | Backend | `8080` | HTTP server port (`application.properties`) |
| `FRONTEND_URL` | Backend | `http://localhost:5173` | Allowed CORS origin in `WebConfig.java` (use the exact HTTPS frontend origin without a trailing slash on Render) |
| `VITE_API` | Frontend | `http://localhost:8080` (dev) / required in `judge` mode | Base URL for backend API requests in `apiClient.js` (public build-time variable; never displayed in Judge Mode or shipped with hardcoded `localhost` when `VITE_APP_MODE=judge`) |
| `VITE_APP_MODE` | Frontend | `development` | Set to `judge` for presentation mode (hides API Testing, backend URLs, diagnostic badges, and dev banners) |

---

## Troubleshooting

- **Maven build failures:** Verify `java -version` shows JDK 21 and `mvn -version` works in the same terminal. Ensure internet access on first run so Maven Central dependencies download.
- **Port 8080 already in use:** Stop the existing Java/Spring Boot process (`Get-NetTCPConnection -LocalPort 8080` -> `Stop-Process -Id <PID>`) or set `PORT` to another port.
- **Port 5173 already in use:** Stop the existing Node/Vite process or update `FRONTEND_URL` on the backend to match the fallback port Vite picks (e.g., `5174`).
- **CORS errors in browser:** Ensure `FRONTEND_URL` on the backend matches the exact frontend origin (scheme + host + port, no trailing slash).
- **Backend unavailable in UI:** Verify `mvn spring-boot:run` is running and `VITE_API` points to the active backend URL.
- **`npm install` failures:** Clear npm cache (`npm cache clean --force`), check Node/npm versions, and re-run `npm install` inside `frontend/`.

---

## One account, two workspaces

Register once with a username and password. Use **Buyer** to search, raise an SOS, review quotes and accept an offer. Switch to **Supplier** in the sidebar to manage your own inventory and reply to other buyers. Use two different accounts in separate browser profiles to demonstrate a transaction. A buyer cannot quote on their own SOS.

When an inventory-backed offer is accepted, the active request and the winning supplier’s response page show a simulated delivery across the Nagpur industrial cluster. A schematic route, rider, estimated straight-line distance and accelerated countdown illustrate the trip. All positions are synthetic. The timeline completes after 56 seconds without a GPS device, map service, real rider or payment. Reopen the accepted request from history or inbox to resume tracking.

## Hybrid search on Render Free

The FastAPI and MiniLM integration is implemented and has been [demonstrated locally](docs/hybrid-search.md). The local benchmark measured 479.6 MiB RSS with cached weights. Peak usage and cold-start overhead leave insufficient confidence for a 512 MB free instance. The hosted demo keeps `HYBRID_SEARCH_ENABLED=false` and uses deterministic part numbers, specifications, compatibility rules and technician review. Browser OCR remains available.

## Deployment Considerations

For the upgrade from `911f8f0`, follow the [migration, demo and rollback checklist](docs/pre-submission.md) before deploying the API. For a new public demo, follow the [Render Free and Neon deployment guide](docs/render-deployment.md). Prepare an empty demo database or restore a reviewed backup before starting the API with `SPRING_PROFILES_ACTIVE=render`.

- **Database Schema & Migrations:** `spring.jpa.hibernate.ddl-auto=${SPRING_JPA_DDL_AUTO:update}` is convenient for hackathon iteration and initial PostgreSQL schema creation, but **is not a substitute for versioned migrations** (Flyway/Liquibase) once production tables contain live customer data. Switch to `SPRING_JPA_DDL_AUTO=validate` after production schema initialization.
- **Authentication & access control** use a cookie session and an authenticated account ID for ownership checks. Technician invitation redemption is separate from public registration. Only an assigned technician can decide an alternative. See [accounts](docs/astra/accounts.md).
- **Concurrency & Stock Integrity:** Offer acceptance uses conditional database updates (`WHERE accepted_seller_id IS NULL` and `WHERE id = :id AND active = true AND quantity >= 1`) inside `@Transactional` boundaries so concurrent final-unit reservations roll back safely.
- **CORS & Secrets:** Set `FRONTEND_URL` to the exact deployed frontend origin and supply `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` via environment secrets (never commit `.env`).

## WhatsApp supplier notifications

See the [setup and regression guide](docs/whatsapp.md). Messaging is disabled by default. Verified suppliers can also reply through their authenticated inbox.

## Current Limitations

- Delivery is a time-based visualization. There is no physical proof of handoff, OTP delivery channel, payment processing or external logistics integration.
- Public registration does not verify business identity. Use synthetic data for the demonstration.
- A matched repair shop may receive a reliability counter update on acceptance even if a different supplier wins.

## Planned Future Improvements

- **Phase 1 (Persistence - Implemented):** PostgreSQL + Spring Data JPA implementations behind `SellerRepository`, `SosRequestRepository`, `OfferRepository`, and `RequestSellerRepository`, with `memory` profile preserved for PostgreSQL-free runs.
- **Phase 1B (Inventory Intelligence & Alternative Discovery - Implemented):** Persistent JSONB inventory CRUD, soft deletion, `part_compatibilities` catalogue, per-SOS technician approval/rejection gating, `MatchingService` integration, atomic stock reservation, and React Inventory Management + Part Discovery pages.
- **Phase 2 (Messaging & AI):** Gemini-assisted part extraction/photo label reading and live WhatsApp delivery verification.
- **Phase 3 (Fulfillment & Trust):** Backup Circle priority matching, simulated payment protection states, verified handoff, listings/rent-in, and demand trends.
