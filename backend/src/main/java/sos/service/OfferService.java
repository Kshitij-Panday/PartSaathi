package sos.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sos.model.Match;
import sos.model.Offer;
import sos.model.Seller;
import sos.model.SosRequest;
import sos.repository.OfferRepository;
import sos.repository.SellerRepository;
import sos.repository.SosMatchRepository;
import sos.repository.SosRequestRepository;

/**
 * Handles seller offer responses and atomic buyer offer acceptance, including technician approval
 * verification, conditional stock reservation, and credibility counter updates.
 */
@Service
public class OfferService {

  private final SosRequestRepository sosRequestRepository;
  private final SellerRepository sellerRepository;
  private final OfferRepository offerRepository;
  private final SosMatchRepository sosMatchRepository;
  private final MatchingService matchingService;

  public OfferService(
      SosRequestRepository sosRequestRepository,
      SellerRepository sellerRepository,
      OfferRepository offerRepository,
      SosMatchRepository sosMatchRepository,
      MatchingService matchingService) {
    this.sosRequestRepository = sosRequestRepository;
    this.sellerRepository = sellerRepository;
    this.offerRepository = offerRepository;
    this.sosMatchRepository = sosMatchRepository;
    this.matchingService = matchingService;
  }

  @Transactional
  public void submitReply(int requestId, int sellerId, boolean yes, double price) {
    if (!Double.isFinite(price)) {
      throw new IllegalArgumentException("price must be finite");
    }
    if (yes && price <= 0) {
      throw new IllegalArgumentException("price must be positive for a yes reply");
    }
    if (!yes && price != 0) {
      throw new IllegalArgumentException("price must be zero for a no reply");
    }
    SosRequest request = findRequestOrThrow(requestId);
    List<Match> pinged = matchingService.getPingedMatches(request, System.currentTimeMillis());
    if (request.getAcceptedSellerId() != null
        || pinged.stream().noneMatch(match -> match.sellerId() == sellerId)) {
      throw new IllegalStateException("Request closed or seller not pinged");
    }
    offerRepository.save(new Offer(requestId, sellerId, yes, price));
  }

  @Transactional
  public void acceptOffer(int requestId, int sellerId) {
    SosRequest request = findRequestOrThrow(requestId);
    Offer offer = offerRepository.findByRequestIdAndSellerId(requestId, sellerId).orElse(null);
    if (request.getAcceptedSellerId() != null || offer == null || !offer.yes()) {
      throw new IllegalStateException("No open offer");
    }

    Match match =
        sosMatchRepository
            .findByRequestIdAndSellerId(requestId, sellerId)
            .orElseThrow(() -> new IllegalStateException("No open offer"));
    if (!match.isDispatchEligible()) {
      throw new IllegalStateException(
          "Technician approval is required before accepting this potential alternative");
    }

    boolean claimed = sosMatchRepository.claimAndReserveForAcceptance(requestId, match);
    if (!claimed) {
      throw new IllegalStateException("No open offer");
    }

    List<Match> pinged = matchingService.getPingedMatches(request, System.currentTimeMillis());
    Map<Integer, Seller> updatedSellers = new LinkedHashMap<>();

    // Silence lowers reliability: increment asked for every pinged seller.
    for (Match pingedMatch : pinged) {
      Seller pingedSeller = loadForUpdate(updatedSellers, pingedMatch.sellerId());
      pingedSeller.incrementAsked();
    }

    Seller acceptedSeller = loadForUpdate(updatedSellers, sellerId);
    acceptedSeller.incrementHelped();

    Seller buyer = loadForUpdate(updatedSellers, request.getBuyerId());
    buyer.incrementTaken();

    updatedSellers.values().forEach(sellerRepository::save);
  }

  private SosRequest findRequestOrThrow(int requestId) {
    return sosRequestRepository
        .findForDecision(requestId)
        .orElseThrow(() -> new NoSuchElementException("Request not found"));
  }

  private Seller loadForUpdate(Map<Integer, Seller> cache, int sellerId) {
    Seller existing = cache.get(sellerId);
    if (existing != null) {
      return existing;
    }
    Seller loaded =
        sellerRepository
            .findById(sellerId)
            .orElseThrow(() -> new NoSuchElementException("Seller not found"));
    cache.put(sellerId, loaded);
    return loaded;
  }
}
