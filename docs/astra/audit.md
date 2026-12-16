# PartSaathi branch audit · 16 December 2026

**Base selected** — `main` at `190dd9b`, the reviewed PR #1 merge. Its tree `041a400` is identical to `feature/backend-persistence` at `d51df41`. It retains the working PostgreSQL and memory profiles, inventory UI and technician review. The stock and dispatch defects below must be fixed before live use. Preserve the independently tested P3 work without importing its old stock or matching logic.

## History and evidence

- The existing Desktop clone initially held a clean local `main`, tracking `origin/main` on [GitHub](https://github.com/Kshitij-Panday/PartSaathi). Fetch revealed two development heads. No other local branches or worktrees, open PRs or issues were visible. No uncommitted changes were present in this clone. Remote uncommitted edits cannot be observed.
- Shared `a024e5f` (`v0.1-baseline`) contains the initial 67 files, in-memory SOS, scoring and React app. Persistence added `64802b5` then `d51df41` and was merged as `190dd9b`. P3 added `15ea24b`, `891eb02` and, during inspection, `eaeff2a`. Treat P3 as active work and coordinate before porting it.
- Relative to the common ancestor, persistence added 67 and modified 31 files, P3 added 28 and modified 8. Neither deleted files. Comparing main directly to P3 shows 67 absent, 28 new and 35 changed. [File list by commit](file-changes.md).
- No separate master roadmap appeared in the tracked trees, issue list or supplied material. Scope combines both READMEs, API.md, FRONTEND_GUIDE.md, current code and the supplied brief. Each cell describes the **audited commit**, before isolated fixes. [Current progress](progress.md) tracks changes after that.

## Feature matrix

**V** = Completed and verified · **U** = Implemented but unverified · **P** = Partially implemented · **B** = Broken · **M** = Missing · **X** = Blocked by external dependency. V applies to the stated check only. P0 covers correctness and release blockers, P1 covers integration and efficiency, P2 covers later product work.

| Feature | Branch 1 status · persistence / main | Branch 2 status · P3 | Verification result | Remaining work | Priority |
|---|---|---|---|---|---|
| Java 21 / Spring Boot | V | V | Packaged and booted both distinct trees. Main has zero tests, P3 passes 24 | Add regression tests to main | P0 |
| PostgreSQL and JPA repositories | V | M | PG 16.16 persisted SOS, offers, approved match, reservation, edited quantity and JSONB through app restart. Five sellers remained | Test old-schema upgrade separately | P1 |
| Memory fallback | V | V | Both start and serve requests without PostgreSQL | See reservation gap below | P0 |
| Inventory CRUD, search, soft delete | V | M | Six routes, normalized duplicates, invalid quantity, reactivation, masking and JSONB checked | Retain validation and tests | P1 |
| Optional inventory field clearing | B | M | PATCH null left OEM and price 5 unchanged | Define omitted vs cleared field handling | P1 |
| Compatibility catalogue and review | V | M | Three routes, incompatible item excluded, approve/reject verified in browser, approved alt accepted after wave | Keep explicit technician review | P0 |
| Verified equivalent auto-route | U | P | No verified-equivalent seed in main. P3 treats 6205-ZZ as automatically equivalent | Test with vetted fixture. Preserve main rules | P0 |
| Exact, repair, ranking and 30 s waves | V | V | Initial sellers 1/4/2 vs 1/5/4. Fourth seller visible after 30 s. Repair accepted on main | Correct stale API examples | P1 |
| Durable dispatch eligibility | B | M | Main recorded seller 5 UNLOCKED before wave 2 and after REJECT. API still blocked replies | Reconcile DB wave, decision and closed states | P0 |
| Yes/no quotes, closure and retries | V | V | Both replies, unpinged and closed rejection, and second accept checked | Verify overlapping changes and idempotency | P1 |
| Quote validation | B | B | Both accepted a negative Yes price over HTTP | Validate fields, domain bounds and errors | P0 |
| Credibility, fees and masking | V | V | Seller 1 went 0.84 → 0.85, buyer 3 showed an 8% fee. Only winner revealed | Exercise 2% and 5% boundaries and counter races | P1 |
| Basic offer acceptance | V | V | Browser accepted ₹452 and restored closed request on reload | Preserve contract | P0 |
| Last-unit reservation and match identity | B | M | PG race gave one winner. Both main profiles consumed renamed stock. Memory reported 409 but closed losing SOS, and omitted stockReserved on success | Guard matched seller and SKU and make failure atomic | P0 |
| Dashboard, manual SOS and active workspace | V | V | Production Chromium checked empty input, create, live poll, confirm and reload | Keep manual path | P1 |
| Demo seller console | V | V | Loaded by SOS ID and submitted quote in browser | Keep as manual fallback | P1 |
| Seller inbox, authenticated dashboard and request history | M | M | Only ID lookups, no authenticated queues or history API | Define ownership and paging | P1 |
| Authentication and role authorization | M | M | Demo identity selection and masked labels only | Enforce server-side access before live use | P0 |
| Inventory management UI | P | M | Create, edit, deactivate, show inactive and reactivate worked. Failed seller change retained editable prior rows | Scope rows and forms to seller | P0 |
| Search to SOS handoff | B | M | UNKNOWN-1111-Z opened the sample 6205-2RS | Pass searched text through form and assert submitted part | P0 |
| Active alternatives and loading errors | B | M | Failed fetch for new SOS showed previous match. Duplicate lookups observed | Clear stale matches, guard response IDs, show error | P0 |
| General loading, offline and API errors | P | P | Browser showed offline and 404 errors. No exhaustive loading race coverage | Add slow request and cancellation tests | P1 |
| API testing console | U | U | Source present. Judge build excludes demo tools on main | Exercise dev and judge routes | P2 |
| Deterministic text extraction | P | V | Main narrow regex, P3 10 extraction tests plus contract test and real POST | Compare JS and Java fixtures before port | P1 |
| PaddleOCR label photo and manual fallback | M | V | P3 production scan read synthetic SKF 6205-2RS, confirmation worked, invalid PDF rejected, worker failure kept manual entry | Test real labels, offline assets and cold cost | P1 |
| Gemini text and photo inference in product | M | M | No product inference client. P3 extraction uses Java and local OCR | Decide consent, ambiguity threshold and server budget | P2 |
| WhatsApp client, webhook and parser | M | P | P3 W1 passed 13 local tests. Disabled webhook returned 503. No dispatch call, inbound router is a no-op | Coordinate with P3 on mapping and durable deduplication | P1 |
| Live WhatsApp delivery and reply | M | X | No live business account, template or recipient used | Verify opt-in and provider test setup after wiring | P1 |
| Inventory CSV upload / cleaning | M | M | Manual CRUD only on main | Stream, validate, preview, then confirm | P1 |
| Production build, Docker and deployment | P | P | Both Vite builds passed. Backend Dockerfiles present. Main Compose config validated for DB. No image or live rollout verified | Migrations, runtime limits, origin and readiness checks | P1 |
| Backup Circle priority | M | M | Existing ranking has no circle membership | Define consent and ranking constraints | P2 |
| Simulated payment protection | M | M | No payment states after acceptance | Define permitted transitions and retry tests | P2 |
| Simulated rider tracking and delivery UI | M | M | No fulfillment entity, routes or screen | Link simulated tracking to accepted SOS | P2 |
| Four-digit delivery OTP | M | M | No challenge or verification route | Expiry, attempts and single-use closure | P2 |
| Listings and rent-in | M | M | Inventory is not a booking system | Model availability and prevent overlap | P2 |
| Demand trends | M | M | Dashboard reflects current session only | Aggregate normalized parts over time | P2 |

## How the checks ran

Isolated Git archives kept builds out of the checkout. Maven 3.9.11 and Java 21 built both distinct trees. P3 at `891eb02` passed 11 tests and W1 at `eaeff2a` passed 24. Full Mockito runs required local JVM instrumentation outside the restricted sandbox. All three frontend snapshots passed npm ci and production builds. P3 passed seven Node tests, with identical frontend output before and after W1. Browser tests used real loopback servers, an isolated PG database and synthetic records. No production database or outbound messages were used.

The tests covered all 13 main REST route patterns and the four shared SOS routes. Cold P3 OCR took 21.4 s end to end on this host, including model downloads, with 374 ms inference. Main JS was 231.17 kB (67.49 kB gzip) and judge JS 221.95 kB (65.45 kB gzip). P3 initial JS was 209.49 kB (64.82 kB gzip), with about 50 MiB of build output including deferred worker and WASM assets. This is bundle size, not peak RAM. Small local timing samples do not establish production capacity.

## Where to inspect each flow

Paths below are relative to `backend/src/main/java/sos/` and `frontend/src/`. The [file history](file-changes.md) lists exact paths and tests per commit.

| Area | Key files | Revision |
|---|---|---|
| SOS, routes, waves and identity | `controller/SosController.java`, `service/{SosService,MatchingService,CredibilityService,OfferService}.java` | `a024e5f`, `64802b5`, `d51df41` |
| Database and demo data | `repository/jpa/{JpaSosRequestRepository,JpaOfferRepository,JpaSellerRepository,SellerDataSeeder}.java`, `repository/memory/`, `backend/src/main/resources/application*.properties`, root Compose | `64802b5`, `d51df41` |
| Stock, approval and reservations | `service/{InventoryService,AlternativeDiscoveryService}.java`, `repository/jpa/{JpaSosMatchRepository,SpringDataInventoryRepository}.java`, memory equivalents | `d51df41` |
| Dashboard, form, polling and seller | `App.jsx`, `pages/{Dashboard,NewSos,ActiveRequest,SellerConsolePage,ApiTesting}.jsx`, `hooks/useSos.js`, `services/sosApi.js` | `a024e5f`, `d51df41` |
| Inventory screens and handoff | `pages/{InventoryPage,InventorySearchPage}.jsx`, `components/inventory/`, `components/sos/SosForm.jsx`, `services/inventoryApi.js` | `d51df41` |
| P3 extraction and label reading | `Agents.java`, `service/part/PartNumberExtractor.java`, `components/sos/PartLabelOcrInput.jsx`, `services/{ocrService,partCandidateExtractor}.js` | `15ea24b`, `891eb02` |
| P3 messaging | `whatsapp/service/WhatsAppNotificationService.java`, `whatsapp/webhook/WhatsAppWebhookController.java`, `whatsapp/reply/NoOpSellerReplyRouter.java` | `eaeff2a` |

## Integration order

1. Keep the PR merge as base. Correct acceptance, supplier and SOS data isolation, and dispatch state before side effects. Read the [engineering notes](engineering-notes.md) for verification and resource checks.
2. Review P3 with its owner. Bring over the extractor and tests from `15ea24b` first. Run Spring contract tests on an explicit test profile. Preserve JPA and the technician gate. P3's earlier matching route can expose an unapproved alternative.
3. Review `891eb02` separately. Retain main navigation, judge mode, search handoff and validation. Keep scans optional, lazy and user-confirmed. Compare browser bundle cost, model origins and manual recovery.
4. Coordinate W1 `eaeff2a` with the teammate handling inbound replies. Keep messaging disabled until verified seller correlation, durable dispatch and test recipients exist. Recheck branch tips before each port.
5. A read-only three-way comparison flagged conflicts in `backend/pom.xml`, `backend/src/main/resources/application.properties` and `frontend/src/App.jsx`. Also review shared `SosForm.jsx` manually. Preserve both sets of configuration and regenerate the lockfile only for approved dependencies. No merge was attempted.
