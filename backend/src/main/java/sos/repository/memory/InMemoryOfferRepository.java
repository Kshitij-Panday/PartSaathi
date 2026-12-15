package sos.repository.memory;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.Offer;
import sos.repository.OfferRepository;

/**
 * Temporary in-memory OfferRepository keyed by (requestId, sellerId).
 */
@Repository
@Profile("memory")
public class InMemoryOfferRepository implements OfferRepository {

  private record OfferKey(int requestId, int sellerId) {}

  private final Map<OfferKey, Offer> offers = new ConcurrentHashMap<>();

  @Override
  public Offer save(Offer offer) {
    offers.put(new OfferKey(offer.requestId(), offer.sellerId()), offer);
    return offer;
  }

  @Override
  public Optional<Offer> findByRequestIdAndSellerId(int requestId, int sellerId) {
    return Optional.ofNullable(offers.get(new OfferKey(requestId, sellerId)));
  }

  @Override
  public List<Offer> findByRequestId(int requestId) {
    return offers.values().stream()
        .filter(offer -> offer.requestId() == requestId)
        .toList();
  }
}
