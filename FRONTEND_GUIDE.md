# PartSaathi frontend

[Start the local app](docs/setup.md) · [Architecture](docs/architecture.md) · [HTTP contracts](API.md) · [Browser regression](frontend/tests/browser/README.md)

React 18 runs as a Vite 5 static site. Open [the submitted frontend](https://partsaathi.onrender.com) for the public demo. Use local memory mode for testing that creates data.

## Runtime and build

| Setting | Local development | Submitted static site |
|---|---|---|
| Site origin | `http://localhost:5173` | `https://partsaathi.onrender.com` |
| `VITE_API` | `http://localhost:8080` | `https://partsaathi-api.onrender.com` |
| `VITE_APP_MODE` | `development` | `judge` |
| Command from `frontend` after `npm ci` | `npm run dev` | `npm run build -- --mode render` |
| Output | Vite development server | `dist` |

Use the [frontend example](frontend/.env.example) for local public settings. Vite embeds values at build time. The Render build requires an HTTPS API origin. The localhost fallback exists only in non-judge development. Judge mode hides developer controls. Spring still authorizes each request.

[App.jsx](frontend/src/App.jsx) uses hash routes. Refreshing `/#history` loads the static root and restores the page if permitted. No per-route files or redirect rules are needed.

## Identity and navigation

[AccountGate](frontend/src/auth/Account.jsx) restores the session, limits pages to the selected workspace and keeps the choice in tab storage. A normal registration starts in Buyer. Email and mobile are optional and do not enable recovery or WhatsApp. A technician has a separate invitation and review flow.

[apiClient.js](frontend/src/services/apiClient.js) includes cookies, `X-PartSaathi: 1` and, when signed in, `X-Account` and `X-Workspace`. It lets the browser generate multipart boundaries. Accounts share cookies across tabs in one profile. Use separate profiles to demonstrate two people.

| Screen | What to verify |
|---|---|
| Supplier Inventory Workspace | Only the signed-in supplier's catalogue is editable. Bulk import stages CSV/XLSX or [reviewed register rows](docs/paper-register.md). Check mapping and duplicate warnings before confirmation. |
| Part & Alternative Search | Typed and confirmed label text use `POST /inventory/search`. Check the identifier, manufacturer and requirements. Related results have unverified fit. A technician reviews assigned alternatives here. |
| Raise Emergency SOS | Verify the requested number before submitting. Dispatch can include multiple suppliers. The search listing does not select a winner. |
| Active SOS Workspace | The owner monitors waves, assigns substitute review and accepts an eligible quote. The API rechecks stock and approval. |
| Supplier inbox | Open an eligible request and send a positive price or decline. A supplier sees their own quote. |
| Request history | Filter the buyer's requests and reopen the same order after login. [RequestFeed](frontend/src/auth/RequestFeed.jsx) also serves the supplier list. |
| [Payment confirmation](frontend/src/components/sos/PaymentConfirmation.jsx) | Check the winning offer, part, supplier and SOS. No money is collected. Continue dismisses the review without a second acceptance. |
| [Simulated delivery](frontend/src/components/delivery/DeliveryTracking.jsx) | The owner and winning supplier can follow progress from acceptance. Reopening does not restart the timer. Repair routes and historical orders without a start timestamp have no trip. |

## Troubleshooting

- **First load stalls** — Allow for the API cold start. [Readiness](https://partsaathi-api.onrender.com/healthz) reports Spring availability only. Verify the session and a search separately.
- **401 after refresh** — Sign in again after server sleep or restart. Check that the browser permits the partitioned cookie. Avoid mixing hostnames locally.
- **403** — Check the workspace, ownership and allowed frontend origin. An unassigned technician cannot decide a match.
- **OCR is slow** — First use loads browser assets and models. Try a clear image, review ambiguous digits and use manual input if needed. The local Python ranker is independent of OCR.
- **Search ranking disabled** — Expected on the hosted demo. See [search classification and fallback](docs/hybrid-search.md).
- **Unexpected stock or quote conflict** — Refresh the order or batch and read its status before retrying. Acceptance reserves inventory. Payment review never changes stock.
