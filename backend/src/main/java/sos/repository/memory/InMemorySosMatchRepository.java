package sos.repository.memory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.Match;
import sos.model.SosRequest;
import sos.repository.InventoryRepository;
import sos.repository.SosMatchRepository;
import sos.repository.SosRequestRepository;

/**
 * In-memory SosMatchRepository active when running with the "memory" profile.
 */
@Repository
@Profile("memory")
public class InMemorySosMatchRepository implements SosMatchRepository {

  private final SosRequestRepository sosRequestRepository;
  private final InventoryRepository inventoryRepository;

  public InMemorySosMatchRepository(
      SosRequestRepository sosRequestRepository, InventoryRepository inventoryRepository) {
    this.sosRequestRepository = sosRequestRepository;
    this.inventoryRepository = inventoryRepository;
  }

  @Override
  public List<Match> findByRequestId(int requestId) {
    return sosRequestRepository.findById(requestId).map(SosRequest::getQueue).orElse(List.of());
  }

  @Override
  public Optional<Match> findByRequestIdAndMatchId(int requestId, int matchId) {
    return findByRequestId(requestId).stream()
        .filter(m -> m.id() != null && m.id() == matchId)
        .findFirst();
  }

  @Override
  public Optional<Match> findByRequestIdAndSellerId(int requestId, int sellerId) {
    return findByRequestId(requestId).stream()
        .filter(m -> m.sellerId() == sellerId)
        .findFirst();
  }

  @Override
  public synchronized Match recordTechnicianDecision(
      int requestId, int matchId, String decision, String notes, Instant decidedAt) {
    SosRequest req =
        sosRequestRepository
            .findById(requestId)
            .orElseThrow(() -> new NoSuchElementException("Request not found"));
    if (req.getAcceptedSellerId() != null) {
      throw new IllegalStateException("Request is already accepted");
    }
    List<Match> updated = new ArrayList<>();
    Match target = null;
    for (Match m : req.getQueue()) {
      if (m.id() != null && m.id() == matchId) {
        target =
            new Match(
                m.id(),
                m.sellerId(),
                m.inventoryItemId(),
                m.route(),
                m.score(),
                m.matchedPartNumber(),
                m.compatibilityClassification(),
                m.approvalRequired(),
                decision,
                notes,
                decidedAt,
                m.stockReserved());
        updated.add(target);
      } else {
        updated.add(m);
      }
    }
    if (target == null) {
      throw new NoSuchElementException("Match not found");
    }
    sosRequestRepository.save(
        new SosRequest(
            req.getId(),
            req.getPublicRef(),
            req.getPart(),
            req.getBuyerId(),
            req.getStartTimeMillis(),
            req.getAcceptedSellerId(),
            updated));
    return target;
  }

  @Override
  public synchronized boolean claimAndReserveForAcceptance(int requestId, Match match) {
    SosRequest req = sosRequestRepository.findById(requestId).orElse(null);
    if (req == null || req.getAcceptedSellerId() != null) {
      return false;
    }

    // Decisions take this same monitor. A changed decision invalidates the caller's snapshot.
    int index = req.getQueue().indexOf(match);
    if (index < 0 || !match.isDispatchEligible()) {
      return false;
    }

    List<Match> queue = req.getQueue();
    if (!"repair".equals(match.route())) {
      inventoryRepository.reserveMatchedUnit(match);
      queue = new ArrayList<>(queue);
      queue.set(index, match.withStockReserved());
    }

    // Publish acceptance only after reservation succeeds. Memory has no transaction rollback.
    sosRequestRepository.save(
        new SosRequest(
            req.getId(),
            req.getPublicRef(),
            req.getPart(),
            req.getBuyerId(),
            req.getStartTimeMillis(),
            match.sellerId(),
            queue,
            "repair".equals(match.route()) ? null : Instant.now()));
    return true;
  }
}
