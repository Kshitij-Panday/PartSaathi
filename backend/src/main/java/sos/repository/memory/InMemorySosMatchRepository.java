package sos.repository.memory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.Match;
import sos.model.SosRequest;
import sos.repository.SosMatchRepository;
import sos.repository.SosRequestRepository;

/**
 * In-memory SosMatchRepository active when running with the "memory" profile.
 */
@Repository
@Profile("memory")
public class InMemorySosMatchRepository implements SosMatchRepository {

  private final SosRequestRepository sosRequestRepository;
  private final AtomicInteger fallbackMatchId = new AtomicInteger(1);

  public InMemorySosMatchRepository(SosRequestRepository sosRequestRepository) {
    this.sosRequestRepository = sosRequestRepository;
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
            req.getPart(),
            req.getBuyerId(),
            req.getStartTimeMillis(),
            req.getAcceptedSellerId(),
            updated));
    return target;
  }

  @Override
  public synchronized void markStockReserved(int matchId) {
    // No-op beyond in-memory queue
  }

  @Override
  public synchronized boolean tryClaimOpenRequestForAcceptance(int requestId, int acceptedSellerId) {
    SosRequest req = sosRequestRepository.findById(requestId).orElse(null);
    if (req == null || req.getAcceptedSellerId() != null) {
      return false;
    }
    req.setAcceptedSellerId(acceptedSellerId);
    sosRequestRepository.save(req);
    return true;
  }
}
