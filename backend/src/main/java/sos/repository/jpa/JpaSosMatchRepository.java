package sos.repository.jpa;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.Match;
import sos.service.MatchingService;
import sos.repository.InventoryRepository;
import sos.repository.SosMatchRepository;
import sos.repository.jpa.entity.RequestSellerEntity;
import sos.repository.jpa.entity.SellerEntity;
import sos.repository.jpa.entity.SosMatchEntity;

/**
 * PostgreSQL/JPA adapter for SosMatchRepository.
 */
@Repository
@Profile("!memory")
public class JpaSosMatchRepository implements SosMatchRepository {

  private final SpringDataSosMatchRepository matchRepository;
  private final SpringDataSosRequestRepository sosRequestRepository;
  private final SpringDataSellerRepository sellerRepository;
  private final SpringDataRequestSellerRepository requestSellerRepository;
  private final InventoryRepository inventoryRepository;

  public JpaSosMatchRepository(
      SpringDataSosMatchRepository matchRepository,
      SpringDataSosRequestRepository sosRequestRepository,
      SpringDataSellerRepository sellerRepository,
      SpringDataRequestSellerRepository requestSellerRepository,
      InventoryRepository inventoryRepository) {
    this.matchRepository = matchRepository;
    this.sosRequestRepository = sosRequestRepository;
    this.sellerRepository = sellerRepository;
    this.requestSellerRepository = requestSellerRepository;
    this.inventoryRepository = inventoryRepository;
  }

  @Override
  public List<Match> findByRequestId(int requestId) {
    return matchRepository.findBySosRequestIdOrderByRankOrderAsc(requestId).stream()
        .map(JpaSosRequestRepository::toMatchDomain)
        .toList();
  }

  @Override
  public Optional<Match> findByRequestIdAndMatchId(int requestId, int matchId) {
    return matchRepository
        .findByIdAndSosRequestId(matchId, requestId)
        .map(JpaSosRequestRepository::toMatchDomain);
  }

  @Override
  public Optional<Match> findByRequestIdAndSellerId(int requestId, int sellerId) {
    return matchRepository
        .findBySosRequestIdAndSellerId(requestId, sellerId)
        .map(JpaSosRequestRepository::toMatchDomain);
  }

  @Override
  public Match recordTechnicianDecision(
      int requestId, int matchId, String decision, String notes, Instant decidedAt) {
    SosMatchEntity match =
        matchRepository
            .findByIdAndSosRequestId(matchId, requestId)
            .orElseThrow(() -> new NoSuchElementException("Match not found"));

    match.setTechnicianDecision(decision);
    match.setDecisionNotes(notes);
    match.setDecidedAt(decidedAt);

    // Decision and dispatch changes share the request lock held by findForDecision.
    var request = match.getSosRequest();
    long wave = MatchingService.currentWave(request.getCreatedAt().toEpochMilli(), decidedAt.toEpochMilli());
    Map<Integer, RequestSellerEntity> dispatch = new HashMap<>();
    for (var row : requestSellerRepository.findBySosRequestId(requestId)) {
      dispatch.put(row.getSeller().getId(), row);
    }

    // Filtering out a rejected seller can move a later alternative into the current wave.
    int eligibleIndex = 0;
    for (SosMatchEntity candidate : request.getMatches()) {
      var row = dispatch.get(candidate.getSeller().getId());
      if (!JpaSosRequestRepository.toMatchDomain(candidate).isDispatchEligible()) {
        if (row != null && RequestSellerEntity.DISPATCH_UNLOCKED.equals(row.getDispatchStatus())) {
          row.setDispatchStatus(RequestSellerEntity.DISPATCH_MATCHED);
        }
        continue;
      }
      int number = eligibleIndex++ / MatchingService.WAVE_SIZE + 1;
      candidate.setWaveOrder(number);
      String status = number <= wave
          ? RequestSellerEntity.DISPATCH_UNLOCKED : RequestSellerEntity.DISPATCH_MATCHED;
      if (row == null) {
        requestSellerRepository.save(new RequestSellerEntity(
            request, candidate.getSeller(), number, status, null, RequestSellerEntity.RESPONSE_PENDING));
      } else if (!RequestSellerEntity.DISPATCH_NOTIFIED.equals(row.getDispatchStatus())) {
        row.setWaveNumber(number);
        row.setDispatchStatus(status);
      }
    }
    return JpaSosRequestRepository.toMatchDomain(match);
  }

  @Override
  public boolean claimAndReserveForAcceptance(int requestId, Match match) throws IllegalStateException {
    SellerEntity acceptedSeller = sellerRepository.getReferenceById(match.sellerId());
    // The timestamp only becomes visible with a committed reservation. Repairs have no shipment.
    Instant deliveryStart = "repair".equals(match.route()) ? null : Instant.now();
    if (sosRequestRepository.claimOpenRequest(requestId, acceptedSeller, deliveryStart) != 1) {
      return false;
    }

    // The conditional claim locks the request and clears JPA's persistence context.
    // A concurrent rejection that finished first must roll back this claim.
    if (match.approvalRequired()
        && !findByRequestIdAndSellerId(requestId, match.sellerId())
            .map(Match::isDispatchEligible).orElse(false)) {
      throw new IllegalStateException("Technician approval is required before acceptance");
    }
    if (!"repair".equals(match.route())) {
      inventoryRepository.reserveMatchedUnit(match);
      if (matchRepository.markStockReserved(match.id()) != 1) {
        throw new IllegalStateException("Matched inventory could not be marked reserved");
      }
    }
    return true;
  }
}
