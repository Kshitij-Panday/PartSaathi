package sos.repository.jpa;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.Match;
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

    SosMatchEntity saved = matchRepository.save(match);

    if ("APPROVE".equals(decision)) {
      Optional<RequestSellerEntity> existingDispatch =
          requestSellerRepository.findBySosRequestIdAndSellerId(
              requestId, saved.getSeller().getId());
      if (existingDispatch.isEmpty()) {
        requestSellerRepository.save(
            new RequestSellerEntity(
                saved.getSosRequest(),
                saved.getSeller(),
                saved.getWaveOrder(),
                RequestSellerEntity.DISPATCH_UNLOCKED,
                null,
                RequestSellerEntity.RESPONSE_PENDING));
      } else if (RequestSellerEntity.DISPATCH_MATCHED.equals(
          existingDispatch.get().getDispatchStatus())) {
        existingDispatch.get().setDispatchStatus(RequestSellerEntity.DISPATCH_UNLOCKED);
        requestSellerRepository.save(existingDispatch.get());
      }
    }

    return JpaSosRequestRepository.toMatchDomain(saved);
  }

  @Override
  public boolean claimAndReserveForAcceptance(int requestId, Match match) {
    SellerEntity acceptedSeller = sellerRepository.getReferenceById(match.sellerId());
    if (sosRequestRepository.claimOpenRequest(requestId, acceptedSeller) != 1) {
      return false;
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
