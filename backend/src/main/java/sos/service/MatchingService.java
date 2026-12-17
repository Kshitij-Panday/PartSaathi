package sos.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import sos.model.CompatibilityClassification;
import sos.model.InventoryItem;
import sos.model.Match;
import sos.model.PartCompatibility;
import sos.model.Seller;
import sos.model.SosRequest;
import sos.repository.InventoryRepository;
import sos.repository.PartCompatibilityRepository;
import sos.repository.SellerRepository;

/**
 * Matches and ranks sellers across exact inventory, verified equivalent, technician-reviewed
 * potential alternative, and repair rescue routes, slicing dispatch-eligible waves.
 */
@Service
public class MatchingService {

  public static final int WAVE_SIZE = 3;
  public static final int WAVE_SECONDS = 30; // 180 in real use

  private static final List<String> ROUTE_ORDER = List.of("exact", "equivalent", "repair");

  private final SellerRepository sellerRepository;
  private final InventoryRepository inventoryRepository;
  private final PartCompatibilityRepository compatibilityRepository;
  private final CredibilityService credibilityService;

  public MatchingService(
      SellerRepository sellerRepository,
      InventoryRepository inventoryRepository,
      PartCompatibilityRepository compatibilityRepository,
      CredibilityService credibilityService) {
    this.sellerRepository = sellerRepository;
    this.inventoryRepository = inventoryRepository;
    this.compatibilityRepository = compatibilityRepository;
    this.credibilityService = credibilityService;
  }

  public List<Match> findCandidates(String part, int buyerId) {
    String requestedPart = InventoryItem.normalizePartNumber(part);

    Map<Integer, List<InventoryItem>> availableBySeller =
        inventoryRepository.findAllActiveAvailable().stream()
            .collect(Collectors.groupingBy(InventoryItem::sellerId));

    List<PartCompatibility> compatibilities =
        compatibilityRepository.findByRequestedPartNumber(requestedPart).stream()
            .filter(c -> c.classification() != CompatibilityClassification.INCOMPATIBLE)
            .toList();

    Map<String, PartCompatibility> verifiedByAltPart =
        compatibilities.stream()
            .filter(c -> c.classification() == CompatibilityClassification.VERIFIED_EQUIVALENT)
            .collect(
                Collectors.toMap(
                    PartCompatibility::alternativePartNumber, Function.identity(), (a, b) -> a));

    Map<String, PartCompatibility> potentialByAltPart =
        compatibilities.stream()
            .filter(
                c ->
                    c.classification()
                        == CompatibilityClassification.POTENTIAL_FUNCTIONAL_ALTERNATIVE)
            .collect(
                Collectors.toMap(
                    PartCompatibility::alternativePartNumber, Function.identity(), (a, b) -> a));

    List<RankedCandidate> dispatchEligible = new ArrayList<>();
    List<RankedCandidate> pendingApproval = new ArrayList<>();

    for (Seller seller : sellerRepository.findAll()) {
      if (seller.getId() == buyerId) {
        continue;
      }

      double score = credibilityService.calculateCredibility(seller) - 0.03 * seller.getKm();
      List<InventoryItem> sellerStock = availableBySeller.getOrDefault(seller.getId(), List.of());

      InventoryItem exactItem =
          sellerStock.stream()
              .filter(item -> item.normalizedPartNumber().equals(requestedPart))
              .findFirst()
              .orElse(null);

      if (exactItem != null) {
        dispatchEligible.add(
            new RankedCandidate(
                0,
                new Match(
                    null,
                    seller.getId(),
                    exactItem.id(),
                    "exact",
                    score,
                    exactItem.normalizedPartNumber(),
                    "EXACT",
                    false,
                    null,
                    null,
                    null,
                    false)));
        continue;
      }

      InventoryItem verifiedItem =
          sellerStock.stream()
              .filter(item -> verifiedByAltPart.containsKey(item.normalizedPartNumber()))
              .findFirst()
              .orElse(null);

      if (verifiedItem != null) {
        dispatchEligible.add(
            new RankedCandidate(
                1,
                new Match(
                    null,
                    seller.getId(),
                    verifiedItem.id(),
                    "equivalent",
                    score,
                    verifiedItem.normalizedPartNumber(),
                    CompatibilityClassification.VERIFIED_EQUIVALENT.name(),
                    false,
                    null,
                    null,
                    null,
                    false)));
        continue;
      }

      InventoryItem potentialItem =
          sellerStock.stream()
              .filter(item -> potentialByAltPart.containsKey(item.normalizedPartNumber()))
              .findFirst()
              .orElse(null);

      if (potentialItem != null) {
        // Potential alternatives remain held for technician approval before dispatch.
        pendingApproval.add(
            new RankedCandidate(
                2,
                new Match(
                    null,
                    seller.getId(),
                    potentialItem.id(),
                    "equivalent",
                    score,
                    potentialItem.normalizedPartNumber(),
                    CompatibilityClassification.POTENTIAL_FUNCTIONAL_ALTERNATIVE.name(),
                    true,
                    "PENDING",
                    null,
                    null,
                    false)));
        continue;
      }

      if ("repair".equals(seller.getKind())) {
        dispatchEligible.add(
            new RankedCandidate(
                3,
                new Match(
                    null,
                    seller.getId(),
                    null,
                    "repair",
                    score,
                    null,
                    "REPAIR",
                    false,
                    null,
                    null,
                    null,
                    false)));
      }
    }

    dispatchEligible.sort(
        Comparator.comparingInt(RankedCandidate::priorityTier)
            .thenComparing(c -> -c.match().score()));
    pendingApproval.sort(Comparator.comparing(c -> -c.match().score()));

    // Best dispatch-eligible seller of each route goes into wave 1.
    Map<String, Match> firstByRoute = new LinkedHashMap<>();
    dispatchEligible.forEach(c -> firstByRoute.putIfAbsent(c.match().route(), c.match()));

    List<Match> queue = new ArrayList<>(firstByRoute.values());
    dispatchEligible.stream()
        .map(RankedCandidate::match)
        .filter(match -> !queue.contains(match))
        .forEach(queue::add);
    pendingApproval.stream().map(RankedCandidate::match).forEach(queue::add);
    return queue;
  }

  public static long currentWave(long startedAt, long nowMillis) {
    return Math.max(0L, nowMillis - startedAt) / (WAVE_SECONDS * 1000L) + 1;
  }

  public List<Match> getPingedMatches(SosRequest request, long nowMillis) {
    List<Match> eligible = request.getQueue().stream().filter(Match::isDispatchEligible).toList();
    long waves = currentWave(request.getStartTimeMillis(), nowMillis);
    int limit = (int) Math.min(eligible.size(), WAVE_SIZE * waves);
    return eligible.subList(0, limit);
  }

  private record RankedCandidate(int priorityTier, Match match) {}
}
