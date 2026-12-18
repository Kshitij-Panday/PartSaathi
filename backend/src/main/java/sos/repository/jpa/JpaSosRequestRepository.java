package sos.repository.jpa;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.Match;
import sos.model.SosRequest;
import sos.repository.SosRequestRepository;
import sos.repository.jpa.entity.RequestSellerEntity;
import sos.repository.jpa.entity.SellerEntity;
import sos.repository.jpa.entity.SosMatchEntity;
import sos.repository.jpa.entity.SosRequestEntity;

/**
 * PostgreSQL/JPA adapter for SosRequestRepository.
 */
@Repository
@Profile("!memory")
public class JpaSosRequestRepository implements SosRequestRepository {

  private static final int WAVE_SIZE = sos.service.MatchingService.WAVE_SIZE;
  private static final String STATUS_OPEN = "OPEN";
  private static final String STATUS_ACCEPTED = "ACCEPTED";

  private final SpringDataSosRequestRepository sosRequestRepository;
  private final SpringDataSellerRepository sellerRepository;
  private final SpringDataRequestSellerRepository requestSellerRepository;

  public JpaSosRequestRepository(
      SpringDataSosRequestRepository sosRequestRepository,
      SpringDataSellerRepository sellerRepository,
      SpringDataRequestSellerRepository requestSellerRepository) {
    this.sosRequestRepository = sosRequestRepository;
    this.sellerRepository = sellerRepository;
    this.requestSellerRepository = requestSellerRepository;
  }

  @Override
  public SosRequest save(SosRequest request) {
    if (request.getId() == null) {
      return createNew(request);
    }
    return updateExisting(request);
  }

  @Override
  public Optional<SosRequest> findForDecision(int id) {
    return sosRequestRepository.findByIdForUpdate(id).flatMap(locked -> findById(id));
  }

  @Override
  public Optional<SosRequest> findById(int id) {
    return sosRequestRepository.findWithDetailsById(id).map(this::toDomain);
  }

  @Override
  public Optional<Integer> findIdByPublicRef(String publicRef) {
    String normalized = SosRequest.normalizePublicRef(publicRef);
    if (normalized == null) {
      return Optional.empty();
    }
    return sosRequestRepository.findIdByPublicRef(normalized);
  }

  @Override
  public Optional<SosRequest> findOpenForReply(int id) {
    return sosRequestRepository.findByIdForUpdate(id)
        .filter(row -> STATUS_OPEN.equals(row.getStatus()) && row.getAcceptedSeller() == null)
        .flatMap(row -> findById(id));
  }

  @Override
  public List<SosRequest> findOpenForWhatsApp(long cutoffMillis) {
    return sosRequestRepository
        .findDispatchable(STATUS_OPEN, Instant.ofEpochMilli(cutoffMillis)).stream()
        .map(this::toDomain)
        .toList();
  }

  private SosRequest createNew(SosRequest request) {
    SellerEntity buyer =
        sellerRepository
            .findById(request.getBuyerId())
            .orElseThrow(() -> new NoSuchElementException("Unknown buyer"));
    SellerEntity acceptedSeller =
        request.getAcceptedSellerId() == null
            ? null
            : sellerRepository
                .findById(request.getAcceptedSellerId())
                .orElseThrow(() -> new NoSuchElementException("Seller not found"));

    SosRequestEntity entity =
        new SosRequestEntity(
            buyer,
            request.getPublicRef(),
            request.getPart(),
            acceptedSeller == null ? STATUS_OPEN : STATUS_ACCEPTED,
            acceptedSeller,
            Instant.ofEpochMilli(request.getStartTimeMillis()));

    List<Integer> sellerIds = request.getQueue().stream().map(Match::sellerId).toList();
    Map<Integer, SellerEntity> sellersById =
        sellerRepository.findAllById(sellerIds).stream()
            .collect(Collectors.toMap(SellerEntity::getId, Function.identity()));

    int eligibleCount = 0;
    for (int i = 0; i < request.getQueue().size(); i++) {
      Match match = request.getQueue().get(i);
      SellerEntity matchedSeller = sellersById.get(match.sellerId());
      if (matchedSeller == null) {
        throw new NoSuchElementException("Seller not found");
      }
      int rankOrder = i + 1;
      int waveOrder = match.isDispatchEligible() ? ((eligibleCount++ / WAVE_SIZE) + 1) : 1;
      entity
          .getMatches()
          .add(
              new SosMatchEntity(
                  entity,
                  matchedSeller,
                  match.inventoryItemId(),
                  match.route(),
                  match.score(),
                  matchedSeller.getKm(),
                  rankOrder,
                  waveOrder,
                  match.matchedPartNumber(),
                  match.compatibilityClassification(),
                  match.approvalRequired(),
                  match.technicianDecision(),
                  match.decisionNotes(),
                  match.decidedAt(),
                  match.stockReserved()));
    }

    SosRequestEntity saved = sosRequestRepository.save(entity);

    // Only dispatch-eligible matches enter request_sellers; pending potential alternatives wait for technician approval.
    List<RequestSellerEntity> dispatchRecords = new ArrayList<>();
    for (SosMatchEntity matchEntity : saved.getMatches()) {
      if (matchEntity.isApprovalRequired()
          && !"APPROVE".equals(matchEntity.getTechnicianDecision())) {
        continue;
      }
      String dispatchStatus =
          matchEntity.getWaveOrder() == 1
              ? RequestSellerEntity.DISPATCH_UNLOCKED
              : RequestSellerEntity.DISPATCH_MATCHED;
      dispatchRecords.add(
          new RequestSellerEntity(
              saved,
              matchEntity.getSeller(),
              matchEntity.getWaveOrder(),
              dispatchStatus,
              null,
              RequestSellerEntity.RESPONSE_PENDING));
    }
    if (!dispatchRecords.isEmpty()) {
      requestSellerRepository.saveAll(dispatchRecords);
    }

    request.setId(saved.getId());
    return toDomain(saved);
  }

  private SosRequest updateExisting(SosRequest request) {
    SosRequestEntity existing =
        sosRequestRepository
            .findWithDetailsById(request.getId())
            .orElseThrow(() -> new NoSuchElementException("Request not found"));

    SellerEntity acceptedSeller =
        request.getAcceptedSellerId() == null
            ? null
            : sellerRepository
                .findById(request.getAcceptedSellerId())
                .orElseThrow(() -> new NoSuchElementException("Seller not found"));

    existing.setAcceptedSeller(acceptedSeller);
    existing.setStatus(acceptedSeller == null ? STATUS_OPEN : STATUS_ACCEPTED);

    SosRequestEntity saved = sosRequestRepository.save(existing);
    return toDomain(saved);
  }

  private SosRequest toDomain(SosRequestEntity entity) {
    List<Match> queue =
        entity.getMatches().stream().map(JpaSosRequestRepository::toMatchDomain).toList();
    Integer acceptedSellerId =
        entity.getAcceptedSeller() == null ? null : entity.getAcceptedSeller().getId();
    return new SosRequest(
        entity.getId(),
        entity.getPublicRef(),
        entity.getPart(),
        entity.getBuyer().getId(),
        entity.getCreatedAt().toEpochMilli(),
        acceptedSellerId,
        queue,
        entity.getDeliveryStartedAt());
  }

  static Match toMatchDomain(SosMatchEntity m) {
    return new Match(
        m.getId(),
        m.getSeller().getId(),
        m.getInventoryItemId(),
        m.getRoute(),
        m.getScore(),
        m.getMatchedPartNumber(),
        m.getCompatibilityClassification(),
        m.isApprovalRequired(),
        m.getTechnicianDecision(),
        m.getDecisionNotes(),
        m.getDecidedAt(),
        m.isStockReserved());
  }
}
