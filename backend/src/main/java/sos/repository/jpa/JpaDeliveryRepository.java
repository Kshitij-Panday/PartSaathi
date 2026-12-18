package sos.repository.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import sos.delivery.model.Delivery;
import sos.delivery.model.DeliveryStatus;
import sos.delivery.repository.DeliveryRepository;
import sos.repository.jpa.entity.DeliveryEntity;

@Repository
@Profile("!memory")
public class JpaDeliveryRepository implements DeliveryRepository {

  private final SpringDataDeliveryRepository repository;

  public JpaDeliveryRepository(SpringDataDeliveryRepository repository) {
    this.repository = repository;
  }

  @Override
  @Transactional
  public Delivery save(Delivery delivery) {
    Instant now = Instant.now();
    if (delivery.id() == null) {
      DeliveryEntity entity =
          new DeliveryEntity(
              delivery.orderId(),
              delivery.publicRef(),
              delivery.partDescription(),
              delivery.buyerId(),
              delivery.sellerId(),
              delivery.method(),
              delivery.status(),
              delivery.pickupAddress(),
              delivery.destinationAddress(),
              delivery.pickupLat(),
              delivery.pickupLng(),
              delivery.destinationLat(),
              delivery.destinationLng(),
              delivery.providerType(),
              delivery.estimatedArrivalAt(),
              delivery.otpHash(),
              delivery.otpExpiresAt(),
              delivery.otpAttempts(),
              delivery.otpVerified(),
              delivery.createdAt() != null ? delivery.createdAt() : now,
              delivery.updatedAt() != null ? delivery.updatedAt() : now);
      try {
        return toDomain(repository.saveAndFlush(entity));
      } catch (DataIntegrityViolationException ex) {
        throw new IllegalStateException("Delivery already exists for order #" + delivery.orderId());
      }
    }

    DeliveryEntity existing =
        repository
            .findById(delivery.id())
            .orElseThrow(() -> new IllegalStateException("Delivery not found: " + delivery.id()));
    existing.setMethod(delivery.method());
    existing.setStatus(delivery.status());
    existing.setPickupAddress(delivery.pickupAddress());
    existing.setDestinationAddress(delivery.destinationAddress());
    existing.setPickupLat(delivery.pickupLat());
    existing.setPickupLng(delivery.pickupLng());
    existing.setDestinationLat(delivery.destinationLat());
    existing.setDestinationLng(delivery.destinationLng());
    existing.setProviderType(delivery.providerType());
    existing.setEstimatedArrivalAt(delivery.estimatedArrivalAt());
    existing.setOtpHash(delivery.otpHash());
    existing.setOtpExpiresAt(delivery.otpExpiresAt());
    existing.setOtpAttempts(delivery.otpAttempts());
    existing.setOtpVerified(delivery.otpVerified());
    existing.setUpdatedAt(delivery.updatedAt() != null ? delivery.updatedAt() : now);
    return toDomain(repository.save(existing));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Delivery> findById(int id) {
    return repository.findById(id).map(this::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Delivery> findByOrderId(int orderId) {
    return repository.findByOrderId(orderId).map(this::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public List<Delivery> findByStatus(DeliveryStatus status) {
    return repository.findByStatus(status).stream().map(this::toDomain).toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<Delivery> findByBuyerOrSeller(int actorSellerId) {
    return repository.findByBuyerIdOrSellerIdOrderByIdDesc(actorSellerId, actorSellerId).stream()
        .map(this::toDomain)
        .toList();
  }

  private Delivery toDomain(DeliveryEntity e) {
    return new Delivery(
        e.getId(),
        e.getOrderId(),
        e.getPublicRef(),
        e.getPartDescription(),
        e.getBuyerId(),
        e.getSellerId(),
        e.getMethod(),
        e.getStatus(),
        e.getPickupAddress(),
        e.getDestinationAddress(),
        e.getPickupLat(),
        e.getPickupLng(),
        e.getDestinationLat(),
        e.getDestinationLng(),
        e.getProviderType(),
        e.getEstimatedArrivalAt(),
        e.getOtpHash(),
        e.getOtpExpiresAt(),
        e.getOtpAttempts(),
        e.isOtpVerified(),
        e.getCreatedAt(),
        e.getUpdatedAt());
  }
}
