# PartSaathi progress · 17 December 2026

Branch `feature/astra-core-development` starts at `190dd9b`. The [matrix](audit.md) is a snapshot of the two development heads. This log records verified changes since then. [Engineering notes](engineering-notes.md) cover dependencies and resource checks.

## Stage 0 · Audit complete

Both distinct source trees packaged and started. Three frontend snapshots built. PostgreSQL restart, timed waves, inventory, offers and the OCR fallback were exercised. The current P3 branch has an active messaging foundation. Live WhatsApp, production rollout and physical-label accuracy remain unverified. No branches were merged.

## Stage 1 · Matched stock reservation verified

Local commit `83e7f88`. Gemini 4 Hydrogen proposed the repository changes. Review consolidated validation and required a current match before a memory claim. The conditional decrement now checks the row ID, seller, normalized part, activity and quantity. The memory adapter publishes acceptance only after a successful reservation. Repair remains stock-free. Old stock-backed matches missing inventory details now fail closed with HTTP 409 and need a fresh match.

- Four of five new tests failed on `190dd9b`. All five passed on this branch with Java 21 and Maven 3.9.11. Run `mvn -f backend/pom.xml test` to repeat the memory suite.
- Fresh PostgreSQL 16.16 and memory servers both returned 409 for zero, renamed and inactive stock. All three requests stayed open. Renamed and inactive items retained one unit. Two concurrent requests for one unit produced one HTTP 200, one 409, one open request and zero stock. The technician-approved alternative reported `stockReserved=true` after wave two. Repair acceptance remained available.
- No schema, endpoint, ranking or production dependency change. This stage covers reservation integrity only. Simultaneous quantity edits, counter races and concurrent technician decisions need separate coverage.

### Acceptance performance check

Local loopback with separate, equally seeded PostgreSQL databases, 160 MiB Java heaps, Serial GC, two JVM processors each and four DB connections each. Each iteration created a new SOS, submitted a quote and timed only acceptance. Runs alternated the order of the two builds. RSS is the whole JVM high-water mark.

| Warm-up + measured per build | Build | Median | p95 | Peak RSS |
|---|---|---:|---:|---:|
| 20 + 80 | 190dd9b | 33.49 ms | 40.48 ms | 314.7 MiB |
| 20 + 80 | 83e7f88 | 33.11 ms | 43.60 ms | 311.7 MiB |
| 60 + 240 | 190dd9b | 22.89 ms | 32.87 ms | 325.8 MiB |
| 60 + 240 | 83e7f88 | 23.39 ms | 31.76 ms | 334.1 MiB |

The short run had a higher p95. The longer run had a 0.50 ms higher median, 1.11 ms lower p95 and 8.3 MiB higher peak RSS. This is adequate for the next local stage. Deployment sizing still requires realistic inventory and concurrency.

## Stage 2 · Supplier isolation verified

Gemini 4 Hydrogen separated supplier state in `InventoryPage.jsx`. Switching now drops the previous supplier’s draft, edit, deactivation dialog, rows and totals. Only the current load updates the view. A late write can still finish at its original supplier, without refreshing or relabelling the new one.

The [browser suite](../../frontend/tests/browser/README.md) ran against a production Vite build and a disposable Spring memory API. The original passed only the two CRUD scenarios. All 10 passed after the patch, including failed switch and retry, delayed successes and failures, switching during writes, filter races and loads at 390 and 1366 px. A successful write followed by a supplier switch dropped from four calls to three. CRUD stayed at 10 requests. The measured gzip bundle rose from 67,489 to 67,621 bytes. This UI fix does not supply server-side authorization.

## Stage 3 · Active SOS synchronization verified

The earlier handoff left no Stage 3 source changes on the Desktop branch. On 17 December the restarted Gemini 4 Hydrogen stage moved alternatives loading into `useSos.js`. Selection and read guards protect the current SOS from old poll, lookup and restore results. `ActiveRequest.jsx` offers a separate retry. `App.jsx` resets local controls on a request switch.

All 10 targeted Chromium scenarios failed on `1505cad` and passed on the new Vite build. The 10 Stage 2 regressions also passed. Alternatives reads across the targeted scenarios fell from 55 to 24. The gzip bundle changed from 67,621 to 68,146 bytes. The live browser demonstration used synthetic SOS #1, a ₹450 quote and one reserved 6205-2RS unit. Temporary memory data resets when the demo API stops.

Remote `main` now contains the P3 merge at `5d68f5b`. This branch remains separate. Review both App.jsx and SosForm.jsx before integration and keep the OCR confirmation callback. [Six product experiments](ideas.md) are proposals only.

## Stage 4 · Search handoff verified

Gemini 4 Hydrogen’s changes to InventorySearch, InventorySearchPage, App, NewSos and SosForm use the completed search for the draft. The user can edit it, submit it once, or leave and start fresh. A newer unsent query cannot relabel the previous result. All four new cases failed before the fix and passed after it at 390 and 1366 px. All 20 earlier browser checks passed. Prefill adds zero API calls. Gzip JS rose 152 bytes to 68,298. The demo now uses presentation mode to avoid a hardcoded PostgreSQL badge when using memory.

## Stage 5 · Quote and storage validation verified

Hydrogen updated SellerReplyRequest, OfferService, SosService, InventoryService and AlternativeDiscoveryService. A Yes reply needs a positive finite price. A No accepts zero or an omitted price. The API reference now documents normalized code and field limits.

All three new MockMvc cases failed on the previous version. All eight Java tests passed with the patch. An isolated PostgreSQL 16 run rejected 12 invalid writes with HTTP 400. A previous ₹450 quote, a valid 80-character inventory part and a pending technician decision stayed unchanged. Unicode manufacturer names at the limit were accepted. Validation adds no database calls or dependencies.

## Stage 6 · Dispatch timing verified

Hydrogen’s JPA change now ranks eligible matches against the same clock as MatchingService. A narrow request lock serializes technician edits with acceptance, and approved stock is rechecked after the claim. Prior notifications are retained. Existing rows update in the transaction. Dispatch reads are batched per decision.

The previous PostgreSQL build showed seller 5 as wave 1 UNLOCKED while the API hid it. The corrected build showed wave 2 MATCHED before 30 seconds, UNLOCKED after the cutoff, and no eligible reply after rejection. Repeated decisions created no duplicates. A first-wave opening was used immediately. Closed requests rejected edits and persisted after restart. All 9 Java tests and the 12 invalid-write HTTP checks passed. The 24 Chromium cases used the completed Stage 4 frontend.

Still open are load testing of competing transactions, stock edits racing acceptance, counter reliability and migration of already inconsistent records. No real sellers were contacted.

## Prioritized work

5. **P0** Test simultaneous inventory edits, acceptance and counter updates under contention. Reconcile legacy dispatch rows in a reviewed migration.
6. **Release blocker** Implement server-side identity and assignment rules before public deployment. Protect seller edits, quote ownership, buyer acceptance and technician review. Define a migration path for legacy matches.
7. **P1** Profile inventory scans and polling. Set up versioned migrations, deployment checks, explicit field-clearing semantics and CSV preview.
8. **P1** Coordinate P3 extraction, OCR assets and WhatsApp routing before any port. Keep provider credentials out of the browser. Preserve manual paths.
9. **P2** Prioritize the remaining roadmap with the team. See the matrix for delivery, OTP, simulated payments, Backup Circle, rentals, trends, AI, inbox and request history.

## Handoff rule

Release one [Gemini Hydrogen task](next-prompt.md) at a time. Check current branch, worktree and teammate updates before changing a file. Record checks, resource impact and unresolved issues here. If a check fails, stay on that task. Do not merge, push or run against production.

## Stage 7 · Design drafted, assignment scope selected

The [access design](access-design.md) covers all four existing controllers and tests for unauthorized cross-organization actions. Hydrogen’s draft was reviewed against current ownership gaps. The owner selected platform technicians assigned to the specific SOS. No sign-in or migration code has been applied. The Stage 6 PostgreSQL demo uses isolated synthetic data and presentation mode.

The separate [Hydrogen review log](review-log.md) records independent investigations during the usage reset window. These are proposals, with no production changes.

## 17 December · Branch refresh and independent reviews

A fresh fetch and remote head check found three branches. PR #2 merged P3 into main. Main `5d68f5b` and P3 `b6e3092` share tree `2b56dcc`. Persistence stays at `d51df41`. The upstream delta against `190dd9b` spans 36 files. An isolated upstream build passed 24 Java and seven OCR tests. Vite built with a large-chunk warning. Incoming WhatsApp replies still use NoOpSellerReplyRouter. No live provider calls were made.

The overlapping files are backend/pom.xml, frontend/src/App.jsx and frontend/src/components/sos/SosForm.jsx. Preserve both sets of tests and the editable search handoff when reviewing OCR integration. No merge or push occurred. Hydrogen completed four source-referenced reviews on assignment, concurrent stock edits, counters and memory. Their proposals await implementation and testing.

## Stage 7 · Account prototype on a separate branch · 17 December 2026

Only `feature/authentication-authorization` adds sign-in. Astra stays at `30695ee`. The [account guide](accounts.md) explains roles, the demo and integration boundaries. No production database, remote branch or team working copy was changed.

- Peer review covered Kshitij's persistence and inventory branch at `d51df41`, Shreyas's extraction, OCR and WhatsApp foundation merged into origin/main at `5d68f5b`, and Shreyas's newer `feature/p3-whatsapp-w2` at `4f8a5a7`. W2 adds scheduled dispatch, persistent notification and inbound message claims, retry handling and seller reply routing. Its isolated checkout passed 44 tests including all six opt-in PostgreSQL tests. No real messages were sent. These P3 features remain separate from the account branch.
- Authentication covers username registration, login, logout, session restoration and expiry. The server checks buyer ownership, supplier identity and dispatch eligibility. Assigned platform technicians review only an open SOS for up to 24 hours. The buyer may remove or replace them. A review records the actor and decision time. New accounts cannot claim historical sellers.
- Hydrogen supplied permission test scenarios. All 12 Spring tests passed, including cross-account requests, quotes, stock, assignment and revoked access. The Vite production build and a Chromium run on disposable PostgreSQL 16 covered three accounts, review, removal, sign-out and sign-in. A separate exact-match request reduced the supplier's stock from three to two on acceptance.
- The earlier 24 browser cases assume an unauthenticated demo and supplier switching. Their results apply to Astra only. The new branch uses the authenticated browser test. Remaining work includes organization membership, invitation lifecycle, password recovery, individual inboxes and a versioned migration plan. No legacy identities were backfilled.

## Stage 8A · Account lists · 17 December 2026

On feature/authentication-authorization, GET /sos/inbox and GET /sos/history use the session identity. The lists read existing request, match and offer data without marking dispatch or triggering notifications. PostgreSQL uses a bounded query and the memory profile uses the existing wave calculator. Twelve rows per page, newest first. A cursor keeps older pages stable as new requests arrive.

All 16 Spring tests passed, including four new cases covering ownership, wave cutoff and approval, private prices, status changes and pagination. Hydrogen reviewed dispatch and privacy scenarios. Browser and PostgreSQL verification follow in Stage 8B.

## Stage 8B · Supplier inbox and buyer history verified

Added role-specific navigation, search, status filters, paging and ten-second refresh on visible list screens. Selecting a row opens the existing response or acceptance workspace. The account guide describes the workflow. No schema, dispatch, messaging or teammate branch changes.

The final build passed all 17 Spring tests and Vite production compilation. A Chromium run on PostgreSQL verified supplier discovery without number entry, buyer search and reset, automatic quote updates, acceptance, stock reservation, fresh-session history and a 390-pixel viewport width check. The account suite also repeated the technician assignment and removal workflow. An additional regression covers rejected substitute prices and unanswered closed requests.

The PostgreSQL wave trial used four exact suppliers and a seeded repair shop. The initial test expected three exact suppliers. The existing routing algorithm reserves one of those slots for repair. Comparing against the buyer's actual queue confirmed two exact matches plus repair initially, all four exact suppliers after 31 seconds on the open request, and no late delivery for a closed one. Fifteen buyer requests returned 12 and 3 distinct rows. Rival prices stayed private. Only synthetic local accounts were used, with no external messages.

The earlier unauthenticated browser suites still belong to the Astra demo. The live lists use polling and do not provide push notifications. Repeat the account workflow with frontend/tests/browser/accounts.cjs as described in accounts.md.

## PR #5 · Integration with main · 17 December 2026

Merged main at df14792 into the feature branch based on 81a6949. Kept the CSV and Excel dependencies, upload limits, provider configuration, account sessions, OCR tools, authenticated FormData, and supplier-specific preview and import history. Protected all six inventory import endpoints and adapted the import test double to the matched-stock reservation contract. The separate WhatsApp W2 PR is outside this merge.

In an isolated clone, 54 Spring tests, one additional PostgreSQL 16 rollback test and seven OCR JavaScript tests passed. The production Vite build passed with large OCR asset warnings. Chromium exercised authenticated CSV upload, preview, confirmation, persisted history, inventory, the OCR input, technician review, buyer history, supplier inbox, acceptance and stock changes. No live WhatsApp messages were sent. Physical label recognition was not evaluated.
