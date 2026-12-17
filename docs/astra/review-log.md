# Hydrogen review log

Only documents checked against the current branch are linked here. Feature behavior still requires implementation and runtime tests.

## Assignment · proposed work

SosAlternativeController (getSosAlternatives, decideAlternativeMatch) and AlternativeDiscoveryService (getSosAlternatives, recordDecision) expose per-SOS alternative retrieval and technician approval or rejection without verifying caller identity, technician role, or explicit assignment to requestId. Any caller can read alternatives or invoke recordDecision on an open SosRequest (where acceptedSellerId is null) and trigger JpaSosMatchRepository.recordTechnicianDecision to mutate TechnicianDecision and dispatch eligibility.

Introduce an identity-provider-agnostic caller context abstraction supplying the authenticated principal and roles. Enforce the platform technician role at SosAlternativeController and pass the caller identity to AlternativeDiscoveryService.getSosAlternatives and AlternativeDiscoveryService.recordDecision. Store explicit technician assignments per SosRequest and verify active assignment and technician role inside recordDecision under the existing findForDecision lock before calling JpaSosMatchRepository.recordTechnicianDecision, rejecting unauthorized, unassigned, or non-technician callers.

Test SosAlternativeController and AlternativeDiscoveryService.recordDecision for: (1) unassigned role, where a caller lacking the platform technician role is denied; (2) mismatched request, where a technician assigned only to another requestId or a matchId outside requestId is rejected; (3) closed request, where non-null acceptedSellerId fails with IllegalStateException; and (4) revocation during approval, where revoking the technician role or request assignment concurrently with recordDecision aborts before persisting the decision or updating dispatch.

Source lines checked at 86ae8ec — “SosAlternativeController.java” line 18, “AlternativeDiscoveryService.java” line 36.

## Concurrency · proposed work

InventoryService.updateItem and deactivateItem perform read-modify-write via findById and save without row or version locking. When updateItem runs concurrently with reserveOneUnit or another updateItem, each transaction reads a stale InventoryItem snapshot and JpaInventoryRepository.save unconditionally overwrites all fields including quantity. A concurrent price or metadata edit with null quantity writes back the stale existing.quantity(), silently erasing a reserveOneUnit decrement or competing quantity change.

Add a pessimistic write-locked lookup method using LockModeType.PESSIMISTIC_WRITE in SpringDataInventoryRepository and expose it through InventoryRepository for write paths. Use that locked lookup in InventoryService.updateItem and deactivateItem so concurrent edits and reserveOneUnit serialize on the database row instead of reading stale snapshots. Re-fetch the locked entity inside JpaInventoryRepository.save or pass only mutated fields so no transaction overwrites newer committed quantity or metadata.

Seed one active InventoryItem with quantity 5 and price 10.0. Run two threads behind a two-party barrier: Thread A calls updateItem with a new price and null quantity while Thread B calls reserveOneUnit (and in a second case, updateItem with new quantity). Hold Thread A between read and save using a test latch or spy until Thread B attempts its write, then release both. Assert final quantity equals 4 and price equals the updated value.

Source lines checked at 86ae8ec — “InventoryService.java” line 164, “JpaInventoryRepository.java” line 64.

## Counters · proposed work

Across distinct SOS requests, concurrent acceptOffer transactions claim different requestId rows, so claimAndReserveForAcceptance does not serialize them when they share a seller or buyer. Despite its name, loadForUpdate calls JpaSellerRepository.findById without locking, so overlapping transactions read the same asked, helped, and taken counts in memory. JpaSellerRepository.save then overwrites those counters with absolute values, losing increments and skewing CredibilityService scores.

Add an atomic counter-increment repository method, such as a single update query incrementing asked, helped, and taken deltas per sellerId, or pessimistic row locking in deterministic ascending sellerId order to prevent deadlocks. Update OfferService.acceptOffer to apply per-seller deltas instead of overwriting absolute counts via JpaSellerRepository.save. Keep the change bounded to OfferService, SellerRepository, and JpaSellerRepository.

Write a concurrency integration test using the non-memory JPA profile with N distinct open SOS requests sharing a buyer and overlapping pinged or accepted sellers. Launch N threads calling OfferService.acceptOffer synchronized with a CountDownLatch so transactions overlap. Await all futures without errors, then assert each seller's persisted asked, helped, and taken counts equal the exact sum of increments across all N acceptances.

Source lines checked at 86ae8ec — “OfferService.java” line 101, “JpaSellerRepository.java” line 68.

## Memory · proposed work

MatchingService.findCandidates loads every active available InventoryItem via inventoryRepository.findAllActiveAvailable() instead of querying only requested and compatible part numbers, and iterates sellerRepository.findAll(). Meanwhile SpringDataSellerRepository annotates findWithInventoryById and findAllByOrderByIdAsc with @EntityGraph(attributePaths = "inventoryItems"), eagerly joining inventory items. During polling in SosService.getStatus and buildResponse, sellerRepository.findById is called per pinged match and for the buyer without needing inventoryItems.

Add a targeted inventory repository query filtered by requestedPart and compatible alternative part numbers so findCandidates avoids loading unrelated stock. Remove @EntityGraph(attributePaths = "inventoryItems") from seller lookups used during matching and polling, or add a lightweight seller query without inventoryItems. In SosService.buildResponse, batch-load pinged sellers and the buyer in one query instead of per-match findById calls.

Write a Spring Boot integration test with Hibernate statistics or SQL statement logging enabled, seeded with multiple sellers, non-matching inventory items, and an active SosRequest. Assert that createRequest executes zero unfiltered inventory scans and zero inventory_items joins on seller reads, and that getStatus polling executes a bounded query count independent of pinged match count while measuring heap allocation or loaded entity counts.

Source lines checked at 86ae8ec — “MatchingService.java” line 53.
