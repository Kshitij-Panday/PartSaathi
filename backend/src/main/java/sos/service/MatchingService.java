package sos.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import sos.model.Match;
import sos.model.Seller;
import sos.model.SosRequest;
import sos.repository.SellerRepository;

/**
 * Matches and ranks sellers across exact, equivalent, and repair rescue routes and slices active waves.
 */
@Service
public class MatchingService {

  public static final int WAVE_SIZE = 3;
  public static final int WAVE_SECONDS = 30; // 180 in real use

  private static final List<String> ROUTE_ORDER = List.of("exact", "equivalent", "repair");
  private static final Map<String, Set<String>> EQUIVALENT_PARTS = Map.of("6205-2RS", Set.of("6205-ZZ"));

  private final SellerRepository sellerRepository;
  private final CredibilityService credibilityService;

  public MatchingService(SellerRepository sellerRepository, CredibilityService credibilityService) {
    this.sellerRepository = sellerRepository;
    this.credibilityService = credibilityService;
  }

  public List<Match> findCandidates(String part, int buyerId) {
    List<Match> candidates = new ArrayList<>();
    for (Seller seller : sellerRepository.findAll()) {
      if (seller.getId() == buyerId) {
        continue;
      }
      String route = resolveRoute(part, seller);
      if (route != null) {
        double score = credibilityService.calculateCredibility(seller) - 0.03 * seller.getKm();
        candidates.add(new Match(seller.getId(), route, score));
      }
    }

    candidates.sort(
        Comparator.<Match>comparingInt(match -> ROUTE_ORDER.indexOf(match.route()))
            .thenComparing(match -> -match.score()));

    // Best of each route goes in wave 1.
    Map<String, Match> firstByRoute = new LinkedHashMap<>();
    candidates.forEach(match -> firstByRoute.putIfAbsent(match.route(), match));
    List<Match> queue = new ArrayList<>(firstByRoute.values());
    candidates.stream().filter(match -> !queue.contains(match)).forEach(queue::add);
    return queue;
  }

  public List<Match> getPingedMatches(SosRequest request, long nowMillis) {
    long waves = (nowMillis - request.getStartTimeMillis()) / (WAVE_SECONDS * 1000L) + 1;
    int limit = (int) Math.min(request.getQueue().size(), WAVE_SIZE * waves);
    return request.getQueue().subList(0, limit);
  }

  private String resolveRoute(String part, Seller seller) {
    if (seller.getStock().contains(part)) {
      return "exact";
    }
    if (!Collections.disjoint(seller.getStock(), EQUIVALENT_PARTS.getOrDefault(part, Set.of()))) {
      return "equivalent";
    }
    if ("repair".equals(seller.getKind())) {
      return "repair";
    }
    return null;
  }
}
