package sos.repository;

import java.util.List;
import java.util.Optional;
import sos.model.Offer;

/**
 * Storage-agnostic repository contract for Offer persistence.
 */
public interface OfferRepository {

  Offer save(Offer offer);

  Optional<Offer> findByRequestIdAndSellerId(int requestId, int sellerId);

  List<Offer> findByRequestId(int requestId);
}
