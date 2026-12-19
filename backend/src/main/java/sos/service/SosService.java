package sos.service;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sos.Agents;
import sos.auth.VerifiedWhatsAppSuppliers;
import sos.dto.response.OfferReplyResponse;
import sos.dto.response.OfferSummaryResponse;
import sos.dto.response.OfferSummaryResponse.ReservedPart;
import sos.dto.response.SosResponse;
import sos.model.Match;
import sos.model.Offer;
import sos.model.Seller;
import sos.model.SosRequest;
import sos.repository.InventoryRepository;
import sos.repository.OfferRepository;
import sos.repository.RequestSellerRepository;
import sos.repository.SellerRepository;
import sos.repository.SosRequestRepository;
import sos.whatsapp.service.SosWaveUnlockedEvent;
import sos.whatsapp.config.WhatsAppProperties;

/**
 * Coordinates the end-to-end SOS request lifecycle and builds API status views.
 */
@Service
public class SosService {

  private static final int DEFAULT_BUYER_ID = 3;
  private static final int MAX_PART_LENGTH = 120;

  private final SosRequestRepository sosRequestRepository;
  private final SellerRepository sellerRepository;
  private final OfferRepository offerRepository;
  private final InventoryRepository inventoryRepository;
  private final RequestSellerRepository requestSellerRepository;
  private final MatchingService matchingService;
  private final OfferService offerService;
  private final CredibilityService credibilityService;
  private final Agents agents;
  private final VerifiedWhatsAppSuppliers contacts;
  private final WhatsAppProperties whatsApp;
  private final ApplicationEventPublisher eventPublisher;

  public SosService(
      SosRequestRepository sosRequestRepository,
      SellerRepository sellerRepository,
      OfferRepository offerRepository,
      InventoryRepository inventoryRepository,
      RequestSellerRepository requestSellerRepository,
      MatchingService matchingService,
      OfferService offerService,
      CredibilityService credibilityService,
      Agents agents,
      VerifiedWhatsAppSuppliers contacts,
      WhatsAppProperties whatsApp,
      ApplicationEventPublisher eventPublisher) {
    this.sosRequestRepository = sosRequestRepository;
    this.sellerRepository = sellerRepository;
    this.offerRepository = offerRepository;
    this.inventoryRepository = inventoryRepository;
    this.requestSellerRepository = requestSellerRepository;
    this.matchingService = matchingService;
    this.offerService = offerService;
    this.credibilityService = credibilityService;
    this.agents = agents;
    this.contacts = contacts;
    this.whatsApp = whatsApp;
    this.eventPublisher = eventPublisher;
  }

  @Transactional
  public SosResponse createRequest(String text, Integer buyer) {
    if (text == null || text.isBlank()) {
      throw new IllegalStateException("Enter a part");
    }
    int buyerId = (buyer == null) ? DEFAULT_BUYER_ID : buyer;
    if (!sellerRepository.existsById(buyerId)) {
      throw new NoSuchElementException("Unknown buyer");
    }

    String part = agents.parseRequest(text);
    if (part != null && part.codePointCount(0, part.length()) > MAX_PART_LENGTH) {
      throw new IllegalArgumentException(
          "Parsed part exceeds maximum length of " + MAX_PART_LENGTH + " characters");
    }
    List<Match> queue = matchingService.findCandidates(part, buyerId);
    // Requests created while messaging is off must never be broadcast on a later restart.
    String ref = whatsApp.canDispatch() && contacts.configured() ? SosRequest.generatePublicRef() : null;
    SosRequest saved = sosRequestRepository.save(
        new SosRequest(null, ref, part, buyerId, System.currentTimeMillis(), null, queue));
    SosResponse response = buildResponse(saved); // includes assignment unlock
    if (ref != null) {
      List<Integer> sellers = matchingService.getPingedMatches(saved, saved.getStartTimeMillis())
          .stream().map(Match::sellerId).toList();
      if (!sellers.isEmpty()) {
        eventPublisher.publishEvent(new SosWaveUnlockedEvent(
            saved.getId(), ref, saved.getPart(), 1, sellers));
      }
    }
    return response;
  }

  @Transactional
  public SosResponse getStatus(int requestId) {
    SosRequest request =
        sosRequestRepository
            .findById(requestId)
            .orElseThrow(() -> new NoSuchElementException("Request not found"));
    return buildResponse(request);
  }

  @Transactional
  public SosResponse replyToRequest(int requestId, int sellerId, boolean yes, double price) {
    offerService.submitReply(requestId, sellerId, yes, price);
    return getStatus(requestId);
  }

  @Transactional
  public SosResponse acceptOffer(int requestId, int sellerId) {
    offerService.acceptOffer(requestId, sellerId);
    return getStatus(requestId);
  }

  private ReservedPart reservedPart(SosRequest request, Match match) {
    if (request.getDeliveryStartedAt() == null || !match.stockReserved()
        || !Objects.equals(request.getAcceptedSellerId(), match.sellerId())) return null;
    // The match records the accepted number even for a substitute or a later catalogue edit.
    String number = match.matchedPartNumber();
    if (match.inventoryItemId() == null) return new ReservedPart(number, null, null, null);
    return inventoryRepository.findById(match.inventoryItemId())
        .filter(item -> item.sellerId() == match.sellerId()
            && Objects.equals(item.normalizedPartNumber(), number))
        .map(item -> new ReservedPart(number, item.description(), item.manufacturer(), item.category().name()))
        .orElseGet(() -> new ReservedPart(number, null, null, null));
  }

  private SosResponse buildResponse(SosRequest request) {
    long now = System.currentTimeMillis();
    List<Match> pinged = matchingService.getPingedMatches(request, now);
    if (request.getAcceptedSellerId() == null && !pinged.isEmpty()) {
      requestSellerRepository.markUnlocked(
          request.getId(), pinged.stream().map(Match::sellerId).toList());
    }

    Map<Integer, Offer> offersBySeller =
        offerRepository.findByRequestId(request.getId()).stream()
            .collect(Collectors.toMap(Offer::sellerId, offer -> offer, (first, second) -> second));

    List<OfferSummaryResponse> offerSummaries =
        pinged.stream()
            .map(
                match -> {
                  Seller seller =
                      sellerRepository
                          .findById(match.sellerId())
                          .orElseThrow(() -> new NoSuchElementException("Seller not found"));
                  String displayName =
                      Objects.equals(request.getAcceptedSellerId(), seller.getId())
                          ? seller.getName()
                          : "Seller " + seller.getId();
                  Offer reply = offersBySeller.get(seller.getId());
                  OfferReplyResponse replyDto =
                      reply == null ? null : new OfferReplyResponse(reply.yes(), reply.price());
                  return new OfferSummaryResponse(
                      seller.getId(),
                      match.route(),
                      seller.getKm(),
                      displayName,
                      credibilityService.calculateCredibility(seller),
                      replyDto,
                      reservedPart(request, match));
                })
            .toList();

    Seller buyer =
        sellerRepository
            .findById(request.getBuyerId())
            .orElseThrow(() -> new NoSuchElementException("Unknown buyer"));

    return new SosResponse(
        request.getId(),
        request.getPart(),
        request.getAcceptedSellerId(),
        (now - request.getStartTimeMillis()) / 1000,
        credibilityService.calculateFeePercent(buyer),
        offerSummaries);
  }
}
