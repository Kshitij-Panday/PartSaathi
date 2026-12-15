# PartSaathi Frontend Guide

Developer onboarding and architecture guide for the PartSaathi React + Vite frontend (`frontend/`).

---

## 1. Frontend Folder Structure

```text
frontend/
  index.html                        # HTML shell & PartSaathi page title
  package.json                      # React 18.3.1, Vite 5.4.11 (no extra runtime libraries)
  package-lock.json                 # Locked npm dependency graph
  vite.config.js                    # @vitejs/plugin-react configuration
  src/
    main.jsx                        # Mounts <App /> and imports ordered stylesheets
    App.jsx                         # Hash-synced screen router & shared useSos() wiring
    services/
      apiClient.js                  # Centralized fetch wrapper, VITE_API base URL, ApiError
      sosApi.js                     # Validated wrappers for the 4 backend SOS endpoints
    hooks/
      useSos.js                     # Shared session state, 3s polling, duplicate-submit guard
    components/
      layout/
        AppLayout.jsx               # Responsive shell (Sidebar + Topbar + workspace)
        Sidebar.jsx                 # Deep navy navigation & backend connection indicator
        Topbar.jsx                  # Screen title, API URL pill, active SOS badge & Raise SOS CTA
      common/
        Button.jsx                  # Reusable button variants (primary, sos, success, danger, etc.)
        ConfirmDialog.jsx           # Modal confirmation dialog for offer acceptance
        EmptyState.jsx              # Empty state card with icon, message & optional CTA
        ErrorMessage.jsx            # Dismissible alert banner for validation & API errors
        Icons.jsx                   # Lightweight inline SVG icons
        LoadingSpinner.jsx          # Accessible status spinner
        StatusBadge.jsx             # Semantic badges (active, accepted, exact, equivalent, repair, etc.)
      sos/
        SosForm.jsx                 # Requirement textarea, example chips, validation & submit
        SosRequestCard.jsx          # Request ID, parsed part, 30s wave countdown, fee & accepted alert
        RequestTimeline.jsx         # Real backend workflow stages (no fabricated rider/OTP states)
        OfferCard.jsx               # Route-coded offer card (exact/equivalent/repair) + accept button
        OfferList.jsx               # Responsive grid of OfferCard items
      seller/
        SellerConsole.jsx           # Demo request loader & pinged offer table
        SellerReplyCard.jsx         # Seller selector, Yes/No toggle & price input
    pages/
      Dashboard.jsx                 # Screen 1: Overview Dashboard & session summary
      NewSos.jsx                    # Screen 2: Raise Emergency SOS
      ActiveRequest.jsx             # Screen 3: Active SOS Workspace (polling, refresh, accept)
      SellerConsolePage.jsx         # Screen 4: Demo Seller Console
      ApiTesting.jsx                # Screen 5: Interactive API Testing Console
    styles/
      variables.css                 # Design tokens (navy sidebar, workspace grey, SOS amber, semantics)
      global.css                    # Base reset, typography, focus rings, utility classes
      layout.css                    # Sidebar, topbar, responsive drawer & media queries
      components.css                # Cards, buttons, badges, forms, tables, timeline, modal, JSON viewer
```

---

## 2. Architecture & Component Responsibilities

### Entry & Routing (`main.jsx`, `App.jsx`)
- `main.jsx` loads `variables.css`, `global.css`, `layout.css`, and `components.css` in order and renders `<App />`.
- `App.jsx` manages screen navigation via URL hash (`#dashboard`, `#new-sos`, `#active`, `#seller-console`, `#api-testing`) without requiring a router dependency, instantiates `useSos()`, and passes synchronized state and callbacks to all 5 pages.

### API Layer (`src/services/`)
- `apiClient.js`: Reads `import.meta.env.VITE_API || "http://localhost:8080"`, executes `fetch` with `Content-Type: application/json`, catches network failures with user-friendly guidance, parses JSON safely, extracts `detail` on non-2xx responses into `ApiError`, and returns `{ data, status, method, path, url, timestamp }`.
- `sosApi.js`: Exports `createSos`, `getSosStatus`, `submitSellerReply`, and `acceptOffer`, validating request parameters and verifying returned `SosResponse` shapes (`id`, `part`, `offers`).

### State & Polling Hook (`src/hooks/useSos.js`)
- Holds shared `activeRequest`, `sessionRequests`, `loading`, `submitting`, `error`, `apiConnected`, `lastOperation`, and `autoPolling`.
- Prevents duplicate submissions with `submittingRef`.
- Stores only the active SOS ID in `sessionStorage` (`partsaathi_active_sos_id`) so refreshing rehydrates via `GET /sos/{id}` rather than silently creating a duplicate `POST /sos`.
- Polls `GET /sos/{id}` every `3000ms` only while `activeRequest` is open (`accepted == null`) and `autoPolling` is enabled; stops automatically once an offer is accepted.
- Marks `apiConnected = true` only after an actual `2xx` backend response.

### Styling (`src/styles/`)
- `variables.css` defines CSS custom properties (navy sidebar `#111d33`, workspace `#f3f5f8`, SOS amber `#ea580c`, success green, danger red).
- `layout.css` handles desktop sticky sidebar and collapses into a slide-over mobile drawer below `960px`.
- `components.css` styles cards, tables, route-accented offer cards, workflow timeline, modal dialog, and JSON viewer.

---

## 3. Component-to-API Mapping

| Page / Component | User Action | Service Function | Backend Endpoint |
|---|---|---|---|
| `NewSos` -> `SosForm` | Submit part requirement | `createSos({ text })` | `POST /sos` |
| `ActiveRequest` / `useSos` | Load by ID, manual refresh, 3s polling, reload rehydration | `getSosStatus(id)` | `GET /sos/{id}` |
| `ActiveRequest` -> `OfferCard` + `ConfirmDialog` | Confirm offer acceptance | `acceptOffer(id, sellerId)` | `POST /sos/{id}/accept/{seller}` |
| `SellerConsolePage` -> `SellerConsole` | Load SOS offers by ID | `getSosStatus(id)` | `GET /sos/{id}` |
| `SellerConsolePage` -> `SellerReplyCard` | Submit seller Yes (with price) or No | `submitSellerReply(id, { seller, yes, price })` | `POST /sos/{id}/reply` |
| `ApiTesting` | Run any of the 4 endpoint test panels | All 4 `sosApi` functions | `POST /sos`, `GET /sos/{id}`, `POST /sos/{id}/reply`, `POST /sos/{id}/accept/{seller}` |

---

## 4. Setup, Configuration & Running Locally

### Install Node.js Dependencies
```powershell
cd frontend
npm install
```

### Configure `VITE_API`
By default, `apiClient.js` targets `http://localhost:8080`. To override locally, create `frontend/.env` (excluded by `.gitignore`):
```env
VITE_API=http://localhost:8080
```
For Vercel deployment, configure `VITE_API` in Project Settings -> Environment Variables (set to the Render backend URL with no trailing slash). Never store API keys or secrets in `VITE_*` variables, as Vite embeds them into client-side browser bundles.

### Start the Vite Development Server
Ensure the Spring Boot backend is running on port `8080`, then:
```powershell
cd frontend
npm run dev
```
Open `http://localhost:5173`.

### Production Build
```powershell
cd frontend
npm run build
```
Outputs bundled static assets to `frontend/dist/`.

---

## 5. Testing Operations Through the UI

1. **Create SOS (`POST /sos`):** Go to **Raise Emergency SOS**, click an example chip (e.g., `"Need SKF bearing 6205-2RS urgently."`) or enter a part description, and click **Raise Emergency SOS**. Verify navigation to **Active SOS Workspace** with the returned `#id`, identified part, `fee_percent`, and wave 1 offers.
2. **Status Refresh & Wave Countdown (`GET /sos/{id}`):** On **Active SOS Workspace**, verify the `30s` wave countdown updates as `seconds` increments via auto-polling or click **Refresh Status**.
3. **Seller Yes & No Replies (`POST /sos/{id}/reply`):** Go to **Demo Seller Console**, load the active SOS ID, pick a pinged seller, submit **Yes (Can Supply)** with a price (e.g., `450`), and optionally pick another seller and submit **No (Unavailable)**.
4. **Accept Offer (`POST /sos/{id}/accept/{seller}`):** Return to **Active SOS Workspace**, click **Accept Offer** on a seller who replied Yes, and confirm in the modal. Verify `Accepted` status, revealed seller name (e.g., `Factory A`), updated credibility scores, and that auto-polling stops.
5. **Developer Inspection:** Open **API Testing** to trigger all 4 endpoints directly and inspect HTTP statuses and raw JSON.

---

## 6. Screen Status: Connected vs. Demo-Only

| Screen | Backend Status | Notes |
|---|---|---|
| **Overview Dashboard** (`Dashboard.jsx`) | Synced with session `useSos` state | Displays current session SOS summary; backend has no historical listing API yet. |
| **Raise Emergency SOS** (`NewSos.jsx`) | Fully connected (`POST /sos`) | Sends `{ text }` directly to backend. |
| **Active SOS Workspace** (`ActiveRequest.jsx`) | Fully connected (`GET /sos/{id}`, `POST /sos/{id}/accept/{seller}`) | Displays real wave timing and offers; does not fabricate rider/OTP/delivery states. |
| **Demo Seller Console** (`SellerConsolePage.jsx`) | **Demo-Only Wrapper** over real `GET /sos/{id}` & `POST /sos/{id}/reply` | Labeled **DEMO SELLER CONSOLE** because seller auth and seller-inbox endpoints are not yet built. |
| **API Testing** (`ApiTesting.jsx`) | Fully connected (all 4 endpoints) | Shows real HTTP status and JSON; connectivity is only marked confirmed after a `2xx` call. |

---

## 7. Troubleshooting Backend Connection Errors

- **"Unable to reach PartSaathi backend at http://localhost:8080":** Confirm `mvn spring-boot:run` is running in `backend/` and listening on port `8080`.
- **CORS blocked in browser DevTools:** Ensure the backend `FRONTEND_URL` matches the exact browser origin (default `http://localhost:5173`).
- **404 `"Request not found"` after backend restart:** The backend currently stores requests in memory; restarting Spring Boot clears previous SOS IDs. Raise a new SOS to continue.
