# PartSaathi

**Industrial Spare Parts Discovery and Emergency Procurement Platform**

PartSaathi helps manufacturing plants and workshops resolve sudden production-line stoppages caused by missing spare parts (bearings, belts, sensors, valves). When a critical line goes down, nearby factories, dealers, and repair shops often already have the part or an acceptable equivalent—PartSaathi discovers those local sources in timed waves and coordinates rapid offer confirmation.

---

## Problem Statement

When an industrial machine stops due to a failed spare part, every minute of downtime is expensive. Nearby factories, local dealers, and repair shops frequently stock the exact part or a workable substitute, but technicians have no fast, structured way to broadcast the urgent need, evaluate alternatives, or verify supplier reliability.

## Proposed Solution

PartSaathi provides a focused emergency procurement workflow:

1. **Emergency SOS Broadcast:** A technician submits a part description or code.
2. **Three Parallel Rescue Routes:** Matching prioritizes **exact part**, **approved equivalent part**, and **repair shop** options.
3. **Wave-Based Dispatch:** Sellers are pinged in waves of 3 (widening every 30 seconds) rather than spamming everyone at once.
4. **Credibility & Fee Scoring:** Seller reliability (response rate + give-vs-take balance) influences ranking and buyer platform fee tiers (`2%`, `5%`, or `8%`), rewarding helpful participants without ever blocking anyone.
5. **Identity Protection Until Acceptance:** Seller names remain masked (`Seller 1`, `Seller 5`, etc.) until the buyer accepts an offer.

---

## Currently Implemented Features

- **Backend REST API (4 Endpoints):**
  - Create SOS request with regex-based part extraction (`POST /sos`).
  - Poll/retrieve live SOS status and active seller wave (`GET /sos/{id}`).
  - Submit seller Yes (with price) or No responses (`POST /sos/{id}/reply`).
  - Accept an open Yes offer, reveal seller identity, and update credibility counters (`POST /sos/{id}/accept/{seller}`).
- **Layered Spring Boot Backend:** Clean separation across Controller, Service, Repository (with in-memory adapters), Model, DTO, Configuration, and Global Exception Handling layers.
- **Sample Seed Dataset:** 5 pre-seeded sample sellers (`Factory A`, `Dealer B`, `Factory C`, `Repair D`, `Factory E`) and an equivalent-part rule (`6205-2RS` -> `6205-ZZ`).
- **PartSaathi React SaaS Frontend:**
  - **Overview Dashboard:** Current session summary, accepted seller highlight, quick navigation, and workflow overview.
  - **Raise Emergency SOS:** Requirement input, example chips, validation, duplicate-submission prevention.
  - **Active SOS Workspace:** Wave countdown (`30s` window), rescue-route-coded offer cards, auto-polling every 3s (auto-stopped upon acceptance), confirmation modal before accepting.
  - **Demo Seller Console:** Clearly labeled demonstration screen to load any SOS by ID and submit Yes/No quotes.
  - **API Testing Console:** Interactive test panels for all 4 endpoints with HTTP status and raw JSON inspection.

---

## Technology Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot `3.5.6`, Maven (`spring-boot-starter-web`) |
| Storage (Current) | Thread-safe in-memory repositories (`ConcurrentHashMap`, `ConcurrentSkipListMap`, `AtomicInteger`) |
| Frontend | React `18.3.1`, Vite `5.4.11`, JavaScript, modular CSS |
| Containerization | Docker (multi-stage Maven + Eclipse Temurin 21 JRE in `backend/Dockerfile`) |

---

## System Architecture

```mermaid
flowchart TD
    A["React Frontend (Vite, Port 5173)"] -->|"HTTP / JSON (CORS via FRONTEND_URL)"| B["Spring Boot Controllers (sos.controller)"]
    B --> C["Service Layer (sos.service + Agents)"]
    C --> D["Repository Interfaces (sos.repository)"]
    D --> E["In-Memory Storage (sos.repository.memory)"]
```

> **Note:** PostgreSQL / Spring Data JPA persistence is planned for a future phase and is **not** yet implemented. Current repositories use temporary in-memory stores that reset when the backend restarts.

---

## Backend Architecture & Package Structure

Root Java package: `sos` (`backend/src/main/java/sos/`)

```text
backend/
  Dockerfile
  pom.xml
  src/main/resources/
    application.properties          # server.port=${PORT:8080}
  src/main/java/sos/
    App.java                        # Spring Boot entry point (@SpringBootApplication)
    Agents.java                     # @Component regex part parser (P3 integration boundary)
    controller/
      SosController.java            # REST endpoints & basic input validation
    service/
      SosService.java               # Orchestrates SOS lifecycle & builds SosResponse
      MatchingService.java          # Route matching, scoring & 30s wave slicing
      OfferService.java             # Seller reply & offer acceptance + counter updates
      CredibilityService.java       # Credibility score & platform fee tier calculations
    repository/
      SellerRepository.java         # Storage-agnostic seller repository interface
      SosRequestRepository.java     # Storage-agnostic SOS request repository interface
      OfferRepository.java          # Storage-agnostic offer repository interface
      memory/
        InMemorySellerRepository.java      # Seeded sample sellers (IDs 1–5)
        InMemorySosRequestRepository.java  # Sequential ID assignment & request map
        InMemoryOfferRepository.java       # Keyed by (requestId, sellerId)
    model/
      Seller.java                   # Seller domain entity
      SosRequest.java               # SOS request entity & ranked match queue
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
- **Service Layer (`sos.service`):** Contains all matching, wave timing, credibility scoring, fee tiering, offer validation, and workflow orchestration.
- **Repository Layer (`sos.repository`, `sos.repository.memory`):** Exposes storage-agnostic interfaces backed by temporary in-memory implementations so PostgreSQL/JPA adapters can replace them without changing service logic.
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
    hooks/
      useSos.js                     # Session state, 3s active polling, duplicate-submit guard
    components/
      layout/                       # AppLayout, Sidebar, Topbar
      common/                       # Button, StatusBadge, ErrorMessage, ConfirmDialog, etc.
      sos/                          # SosForm, SosRequestCard, RequestTimeline, OfferList, OfferCard
      seller/                       # SellerConsole, SellerReplyCard (Demo)
    pages/                          # Dashboard, NewSos, ActiveRequest, SellerConsolePage, ApiTesting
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
| `POST` | `/sos/{id}/accept/{seller}` | Accept a seller's `yes` offer, reveal name, and update credibility |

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

### Run Backend (Terminal 1)
```powershell
cd backend
mvn clean compile
mvn spring-boot:run
```
Backend starts at `http://localhost:8080`.

### Run Frontend (Terminal 2)
```powershell
cd frontend
npm install
npm run dev
```
Frontend starts at `http://localhost:5173`.

### Production Frontend Build
```powershell
cd frontend
npm run build
```

---

## Environment Variables

| Variable | Side | Default | Purpose |
|---|---|---|---|
| `PORT` | Backend | `8080` | HTTP server port (`application.properties`) |
| `FRONTEND_URL` | Backend | `http://localhost:5173` | Allowed CORS origin in `WebConfig.java` (set to Vercel URL without trailing slash in production) |
| `VITE_API` | Frontend | `http://localhost:8080` | Base URL for backend API requests in `apiClient.js` (public build-time variable; never store secrets in `VITE_*`) |

---

## Troubleshooting

- **Maven build failures:** Verify `java -version` shows JDK 21 and `mvn -version` works in the same terminal. Ensure internet access on first run so Maven Central dependencies download.
- **Port 8080 already in use:** Stop the existing Java/Spring Boot process (`Get-NetTCPConnection -LocalPort 8080` -> `Stop-Process -Id <PID>`) or set `PORT` to another port.
- **Port 5173 already in use:** Stop the existing Node/Vite process or update `FRONTEND_URL` on the backend to match the fallback port Vite picks (e.g., `5174`).
- **CORS errors in browser:** Ensure `FRONTEND_URL` on the backend matches the exact frontend origin (scheme + host + port, no trailing slash).
- **Backend unavailable in UI:** Verify `mvn spring-boot:run` is running and `VITE_API` points to the active backend URL.
- **`npm install` failures:** Clear npm cache (`npm cache clean --force`), check Node/npm versions, and re-run `npm install` inside `frontend/`.

---

## Current Limitations

- **In-memory data only:** All SOS requests, offers, and updated seller counters are lost when the backend restarts.
- **No seller authentication or inbox endpoint:** The Seller Console is a demo-only screen requiring an SOS request ID.
- **No historical request listing endpoint:** Only individual requests can be fetched via `GET /sos/{id}`.
- **Unimplemented integrations:** PostgreSQL/JPA, Gemini AI text/photo parsing, WhatsApp Cloud API messaging, delivery/rider tracking, OTP verification, payment protection, and inventory CSV uploads are **not** yet implemented.

## Planned Future Improvements

- **Phase 1 (Persistence):** PostgreSQL + Spring Data JPA implementations behind `SellerRepository`, `SosRequestRepository`, and `OfferRepository`.
- **Phase 2 (Messaging & AI):** Gemini-assisted part extraction/photo label reading and WhatsApp Cloud API seller notifications (retaining the in-app Seller Console and regex parser as fallbacks).
- **Phase 3 (Fulfillment & Trust):** Backup Circle priority matching, simulated payment protection states, simulated rider tracking with 4-digit OTP closure, listings/rent-in, and demand trends.
