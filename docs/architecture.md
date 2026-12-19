# PartSaathi architecture

[Release](../README.md) · [Local setup](setup.md) · [API contracts](../API.md) · [Deployment settings](render-deployment.md)

The submitted deployment runs one static frontend, one Spring Boot API and one external PostgreSQL database. Dashed arrows show optional integrations that are disabled in the public demo.

```mermaid
flowchart LR
  Site["Render Static Site<br/>React 18 + Vite 5"] -->|assets| Browser["Browser<br/>Buyer / Supplier / Technician"]
  Browser <-->|images and reviewed text| OCR["PaddleOCR in browser"]
  Browser <-->|HTTPS and cookie| API["Render Docker<br/>Spring Boot 3.5.6 + Java 21"]
  API <-->|JDBC with TLS| DB[("Neon PostgreSQL 18")]
  API -. local only .-> ML["FastAPI + MiniLM<br/>127.0.0.1:8001"]
  API -. opted-in supplier alerts .-> WA["Meta WhatsApp Cloud API"]
  WA -. signed callbacks .-> API
```

## Trust and state

- React selects an allowed workspace per tab. [Sessions](../backend/src/main/java/sos/auth/Sessions.java) authenticates the server session and interprets the workspace header. [Access](../backend/src/main/java/sos/auth/Access.java) checks ownership, dispatch eligibility and current technician assignments. Only explicitly registered controllers participate in that interceptor. Check this list when adding endpoints.
- One ordinary account has one seller identity across both workspaces. An invitation creates a separate technician account. Buyers can assign a technician to their open request for 24 hours. Optional registration contacts are normalized and unique when present. They are unverified and confer no messaging or recovery rights.
- The server stores sessions in memory. PostgreSQL retains business records across restarts. JPA handles sellers, inventory, compatibility, import batches, SOS requests, matches, offers and messaging records. JDBC handles accounts, assignments and review history. The memory profile substitutes volatile stores for isolated development.
- The Render profile validates the prepared schema. It neither seeds stock nor applies migrations. The runtime uses a direct Neon connection with certificate and hostname verification. [Readiness](../backend/src/main/java/sos/controller/HealthController.java) checks application state without querying PostgreSQL.

## From paper to a search result

1. [Register OCR](paper-register.md) groups browser-recognized regions into rows. The supplier reviews mappings and explicitly selects rows. The browser submits CSV and OCR evidence through the existing import preview. Confirmation commits the selected valid rows. A preview alone does not make stock searchable.
2. A buyer types a query or reviews a label scan. Spring searches active, available inventory. [Search rules](hybrid-search.md) exclude known incompatibilities and conflicting bearing series. Related results do not grant an SOS action. The optional model can rank eligible related text only. Timeouts leave the deterministic results available.
3. A search result identifies a requested part. Dispatch independently determines which sellers are eligible. A recorded potential alternative requires approval for that SOS. Approval does not reserve stock.

## From request to delivery

```mermaid
sequenceDiagram
  participant B as Buyer
  participant A as Spring API
  participant D as PostgreSQL
  participant S as Supplier
  B->>A: Raise SOS
  A->>D: Store request and matches
  S->>A: Read eligible inbox entries
  S->>A: Reply with availability and price
  B->>A: Accept a positive offer
  A->>D: Claim request, reserve stock and update counters
  D-->>A: Commit or roll back
  A-->>B: Accepted offer or conflict
  B->>B: Review quote and continue
  B->>A: Read simulated trip
  S->>A: Read the same trip as winning supplier
```

[MatchingService](../backend/src/main/java/sos/service/MatchingService.java) opens waves of up to three suppliers every 30 seconds. The buyer sees their own history. A supplier sees only eligible requests and their own offer. When enabled, [WhatsApp](whatsapp.md) routes verified replies through the same offer service. The hosted demo uses in-app replies.

[OfferService](../backend/src/main/java/sos/service/OfferService.java) checks that the request is open and the quote is eligible. For an inventory-backed winner, acceptance claims the request, reserves one unit, records the delivery start and updates reliability counters in one transaction. A failed reservation rolls back. The JPA repositories lock the request for review changes and use conditional writes to claim the winner and decrement available stock. Repair routes do not consume stock. Acceptance affects counters for all pinged suppliers, so use isolated data for rehearsals.

[Payment review](registration-contacts.md#buyer-review) reads the accepted offer. Continuing dismisses a tab-local marker. There is no payment processor or second acceptance. The [rider simulation](pre-submission.md#delivery-design) derives a repeatable trip from the accepted order and elapsed time. Only the owning buyer and winning supplier can read it. No external GPS, courier booking or scheduled position writes are involved.

## Release history

| Revision | Schema expected by that release |
|---|---|
| `911f8f0` | Earlier Render baseline |
| `1d528eb` (PR #11) | Nullable delivery timestamp added by [delivery SQL](sql/pre-submission.sql) |
| `2a40417` (PR #12) | Previous schema plus nullable, independently unique [registration contacts](sql/002-registration-contacts.sql) |

Use these milestones to assess schema compatibility. Inspect restored schema state before planning an upgrade. A documentation change requires no migration or service restart.
