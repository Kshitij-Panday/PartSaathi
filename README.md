# PartSaathi

**Industrial spare parts discovery and emergency procurement** · Problem 2 — The Missing Spare Part

A supplier can have the right bearing on a shelf while the only record of it sits in a paper register. PartSaathi turns that register into searchable stock. A buyer can scan the old box, check the fit, request quotes and reserve one unit from the chosen supplier.

[Open the live demo](https://partsaathi.onrender.com) · [API readiness](https://partsaathi-api.onrender.com/healthz) · [Local setup](docs/setup.md) · [Architecture](docs/architecture.md) · [API](API.md)

## Submitted release

The hackathon submission uses [deployment/render-free](https://github.com/Kshitij-Panday/PartSaathi/tree/deployment/render-free) at [2a40417](https://github.com/Kshitij-Panday/PartSaathi/commit/2a4041783f9526436fc532ec7e9ca4648652c151) (PR #12). Use that revision to reproduce the demo. The default branch has a different release history.

The Render API can sleep after 15 minutes without traffic. Allow about a minute or longer for the first request. After a restart, sign in again if the session expired. The first OCR scan also downloads browser assets. Use synthetic details only. Public demo writes persist in PostgreSQL.

| Capability | What the submitted demo does |
|---|---|
| Accounts | Register with a username and password. Email and mobile are optional. Switch between Buyer and Supplier using one account. Technician access requires a separate invitation. |
| Supplier inventory | Enter stock manually, preview CSV or XLSX imports, or review extracted register rows before committing them. |
| Part discovery | Search by code, description, specifications or a reviewed product label. Known incompatibilities are excluded. Related results have unverified fit. Potential substitutes require technician approval. |
| Emergency requests | Dispatch in waves, follow replies in Supplier inbox and Request history, and accept a positive quotation. Stock-backed acceptance reserves one unit. |
| Fulfilment | Review the accepted price and follow a simulated rider. No funds move and no physical delivery is booked. |
| Optional services | The local MiniLM ranker and Meta WhatsApp integration are implemented. AI ranking and live messaging are disabled in the hosted demo. In-app quotes and rule-based search work independently. |

## Try the workflow

For a read-only walkthrough, sign in and try `6205-2RS` under **Part & Alternative Search**. Results depend on current stock. A matching manufacturer alone does not establish fit. For a complete rehearsal use the [isolated memory setup](docs/setup.md) and two browser profiles.

1. **Supplier** — Register, switch to Supplier and add `6206-ZZ`, manufacturer NTN, quantity 7, price ₹350. Use a unique code if that listing already exists.
2. **Buyer** — Register a different account, search for the same code and verify the exact result. Raise an SOS and keep the request number. An SOS reaches eligible suppliers, so check the winning quote before accepting.
3. **Supplier** — Open the same request in Supplier inbox once dispatched. Confirm availability and quote ₹325.
4. **Buyer** — Open Request history, select the quote and accept once. Check the part, supplier and ₹325 on the demo payment screen. Select **Confirm and Continue to Delivery**.
5. **Both** — Follow the same simulated trip. Refresh supplier stock to check that six units remain. Reopening the request does not reserve another unit.

## Documentation

| Task | Guide |
|---|---|
| Run locally, choose storage and test | [Setup](docs/setup.md) · [Browser checks](frontend/tests/browser/README.md) |
| Understand components and permissions | [Architecture](docs/architecture.md) · [Frontend](FRONTEND_GUIDE.md) · [Accounts](docs/astra/accounts.md) |
| Integrate clients | [HTTP API](API.md) · [Contacts and payment](docs/registration-contacts.md) |
| Review OCR and matching | [Paper register](docs/paper-register.md) · [Search rules and evaluation](docs/hybrid-search.md) · [Local ranker](ai-service/README.md) |
| Understand provider integration | [WhatsApp setup and safeguards](docs/whatsapp.md) |
| Operate an independent deployment | [Render and Neon runbook](docs/render-deployment.md) · [Backup and delivery upgrade](docs/pre-submission.md) |

Earlier design notes, audit results and proposed work in [docs/astra](docs/astra) describe development history. Use the guides above for the submitted release.
