package sos.service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sos.dto.request.TechnicianDecisionRequest;
import sos.dto.response.AlternativeInventoryStockResponse;
import sos.dto.response.InventoryAlternativesResponse;
import sos.dto.response.PartAlternativeResponse;
import sos.dto.response.SosAlternativeMatchResponse;
import sos.dto.response.SosAlternativesResponse;
import sos.dto.response.SpecDifferenceResponse;
import sos.model.CompatibilityClassification;
import sos.model.InventoryItem;
import sos.model.Match;
import sos.model.PartCompatibility;
import sos.model.Seller;
import sos.model.SosRequest;
import sos.model.TechnicianDecision;
import sos.repository.InventoryRepository;
import sos.repository.PartCompatibilityRepository;
import sos.repository.SellerRepository;
import sos.repository.SosMatchRepository;
import sos.repository.SosRequestRepository;

/**
 * Provides technical alternative discovery, specification difference comparisons,
 * and per-SOS technician approval/rejection workflows.
 */
@Service
public class AlternativeDiscoveryService {

  private static final int MAX_NOTES_LENGTH = 500;

  private final PartCompatibilityRepository compatibilityRepository;
  private final InventoryRepository inventoryRepository;
  private final SosRequestRepository sosRequestRepository;
  private final SosMatchRepository sosMatchRepository;
  private final SellerRepository sellerRepository;
  private final CredibilityService credibilityService;

  public AlternativeDiscoveryService(
      PartCompatibilityRepository compatibilityRepository,
      InventoryRepository inventoryRepository,
      SosRequestRepository sosRequestRepository,
      SosMatchRepository sosMatchRepository,
      SellerRepository sellerRepository,
      CredibilityService credibilityService) {
    this.compatibilityRepository = compatibilityRepository;
    this.inventoryRepository = inventoryRepository;
    this.sosRequestRepository = sosRequestRepository;
    this.sosMatchRepository = sosMatchRepository;
    this.sellerRepository = sellerRepository;
    this.credibilityService = credibilityService;
  }

  @Transactional(readOnly = true)
  public InventoryAlternativesResponse getInventoryAlternatives(String partNumber) {
    if (partNumber == null || partNumber.isBlank()) {
      throw new IllegalArgumentException("partNumber query parameter is required");
    }
    String normalizedPart = InventoryItem.normalizePartNumber(partNumber);

    List<PartCompatibility> compatibilities =
        compatibilityRepository.findByRequestedPartNumber(normalizedPart).stream()
            .filter(c -> c.classification() != CompatibilityClassification.INCOMPATIBLE)
            .sorted(
                Comparator.comparingInt(
                    c ->
                        c.classification() == CompatibilityClassification.VERIFIED_EQUIVALENT
                            ? 0
                            : 1))
            .toList();

    List<PartAlternativeResponse> alternatives =
        compatibilities.stream()
            .map(
                compat -> {
                  List<AlternativeInventoryStockResponse> stock =
                      inventoryRepository
                          .findActiveAvailableByNormalizedPartNumber(
                              compat.alternativePartNumber())
                          .stream()
                          .map(
                              item ->
                                  new AlternativeInventoryStockResponse(
                                      item.id(),
                                      item.sellerId(),
                                      "Seller " + item.sellerId(),
                                      item.manufacturer(),
                                      item.description(),
                                      item.quantity(),
                                      item.price(),
                                      item.specifications(),
                                      item.stockStatus()))
                          .toList();
                  List<SpecDifferenceResponse> diffs =
                      compat.specificationDifferences().stream()
                          .map(
                              d ->
                                  new SpecDifferenceResponse(
                                      d.attribute(), d.requested(), d.alternative()))
                          .toList();
                  return new PartAlternativeResponse(
                      compat.alternativePartNumber(),
                      compat.category().name(),
                      compat.classification().name(),
                      compat.verificationStatus(),
                      compat.approvalRequired(),
                      compat.evidenceReference(),
                      diffs,
                      compat.requiredChecks(),
                      stock);
                })
            .toList();

    return new InventoryAlternativesResponse(normalizedPart, alternatives);
  }

  @Transactional(readOnly = true)
  public SosAlternativesResponse getSosAlternatives(int requestId) {
    SosRequest request =
        sosRequestRepository
            .findById(requestId)
            .orElseThrow(() -> new NoSuchElementException("Request not found"));

    List<SosAlternativeMatchResponse> matches =
        sosMatchRepository.findByRequestId(requestId).stream()
            .filter(
                m ->
                    m.compatibilityClassification() != null
                        && !"EXACT".equals(m.compatibilityClassification())
                        && !"REPAIR".equals(m.compatibilityClassification()))
            .map(m -> toSosAlternativeResponse(request, m))
            .toList();

    return new SosAlternativesResponse(
        request.getId(), request.getPart(), request.getAcceptedSellerId(), matches);
  }

  @Transactional
  public SosAlternativeMatchResponse recordDecision(
      int requestId, int matchId, TechnicianDecisionRequest body) {
    if (body == null) {
      throw new IllegalArgumentException("Decision payload is required");
    }
    TechnicianDecision decision = TechnicianDecision.parseAction(body.decision());

    SosRequest request =
        sosRequestRepository
            .findForDecision(requestId)
            .orElseThrow(() -> new NoSuchElementException("Request not found"));
    if (request.getAcceptedSellerId() != null) {
      throw new IllegalStateException("Request is already accepted");
    }

    Match match =
        sosMatchRepository
            .findByRequestIdAndMatchId(requestId, matchId)
            .orElseThrow(() -> new NoSuchElementException("Match not found"));

    if (!match.approvalRequired()) {
      throw new IllegalStateException("Match does not require technician alternative approval");
    }

    String notes =
        body.notes() != null && !body.notes().isBlank() ? body.notes().trim() : null;
    if (notes != null && notes.codePointCount(0, notes.length()) > MAX_NOTES_LENGTH) {
      throw new IllegalArgumentException(
          "notes exceeds maximum length of " + MAX_NOTES_LENGTH + " characters");
    }
    Match updated =
        sosMatchRepository.recordTechnicianDecision(
            requestId, matchId, decision.name(), notes, Instant.now());

    return toSosAlternativeResponse(request, updated);
  }

  private SosAlternativeMatchResponse toSosAlternativeResponse(SosRequest request, Match match) {
    Seller seller =
        sellerRepository
            .findById(match.sellerId())
            .orElseThrow(() -> new NoSuchElementException("Seller not found"));

    String sellerName =
        Objects.equals(request.getAcceptedSellerId(), seller.getId())
            ? seller.getName()
            : "Seller " + seller.getId();

    InventoryItem item =
        match.inventoryItemId() != null
            ? inventoryRepository.findById(match.inventoryItemId()).orElse(null)
            : null;

    PartCompatibility compat =
        match.matchedPartNumber() != null
            ? compatibilityRepository
                .findByRequestedPartNumberAndAlternativePartNumber(
                    request.getPart(), match.matchedPartNumber())
                .orElse(null)
            : null;

    List<SpecDifferenceResponse> diffs =
        compat == null
            ? List.of()
            : compat.specificationDifferences().stream()
                .map(d -> new SpecDifferenceResponse(d.attribute(), d.requested(), d.alternative()))
                .toList();

    return new SosAlternativeMatchResponse(
        match.id() != null ? match.id() : 0,
        seller.getId(),
        sellerName,
        match.route(),
        seller.getKm(),
        credibilityService.calculateCredibility(seller),
        match.matchedPartNumber(),
        item != null ? item.manufacturer() : null,
        item != null ? item.description() : null,
        item != null ? item.specifications() : Map.of(),
        match.compatibilityClassification(),
        compat != null ? compat.verificationStatus() : null,
        match.approvalRequired(),
        compat != null ? compat.evidenceReference() : null,
        diffs,
        compat != null ? compat.requiredChecks() : List.of(),
        match.technicianDecision(),
        match.decisionNotes(),
        match.decidedAt(),
        match.stockReserved());
  }
}
