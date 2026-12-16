package sos.repository.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.model.Offer;
import sos.repository.OfferRepository;
import sos.repository.jpa.entity.OfferEntity;
import sos.repository.jpa.entity.RequestSellerEntity;

/**
 * PostgreSQL/JPA adapter for OfferRepository.
 */
@Repository
@Profile("!memory")
public class JpaOfferRepository implements OfferRepository {

  private final SpringDataOfferRepository offerRepository;
  private final SpringDataSosRequestRepository sosRequestRepository;
  private final SpringDataSellerRepository sellerRepository;
  private final SpringDataRequestSellerRepository requestSellerRepository;

  public JpaOfferRepository(
      SpringDataOfferRepository offerRepository,
      SpringDataSosRequestRepository sosRequestRepository,
      SpringDataSellerRepository sellerRepository,
      SpringDataRequestSellerRepository requestSellerRepository) {
    this.offerRepository = offerRepository;
    this.sosRequestRepository = sosRequestRepository;
    this.sellerRepository = sellerRepository;
    this.requestSellerRepository = requestSellerRepository;
  }

  @Override
  public Offer save(Offer offer) {
    Instant now = Instant.now();
    OfferEntity entity =
        offerRepository
            .findBySosRequestIdAndSellerId(offer.requestId(), offer.sellerId())
            .orElseGet(
                () ->
                    new OfferEntity(
                        sosRequestRepository.getReferenceById(offer.requestId()),
                        sellerRepository.getReferenceById(offer.sellerId()),
                        offer.yes(),
                        offer.price(),
                        now));

    entity.setYes(offer.yes());
    entity.setPrice(offer.price());
    entity.setRepliedAt(now);

    OfferEntity saved = offerRepository.save(entity);
    requestSellerRepository.updateResponseStatus(
        offer.requestId(),
        offer.sellerId(),
        offer.yes() ? RequestSellerEntity.RESPONSE_YES : RequestSellerEntity.RESPONSE_NO);
    return toDomain(saved);
  }

  @Override
  public Optional<Offer> findByRequestIdAndSellerId(int requestId, int sellerId) {
    return offerRepository
        .findBySosRequestIdAndSellerId(requestId, sellerId)
        .map(this::toDomain);
  }

  @Override
  public List<Offer> findByRequestId(int requestId) {
    return offerRepository.findBySosRequestId(requestId).stream().map(this::toDomain).toList();
  }

  private Offer toDomain(OfferEntity entity) {
    return new Offer(
        entity.getSosRequest().getId(),
        entity.getSeller().getId(),
        entity.isYes(),
        entity.getPrice());
  }
}
