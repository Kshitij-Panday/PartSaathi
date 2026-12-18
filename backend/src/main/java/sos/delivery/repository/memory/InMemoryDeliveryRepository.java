package sos.delivery.repository.memory;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.delivery.model.Delivery;
import sos.delivery.model.DeliveryStatus;
import sos.delivery.repository.DeliveryRepository;

@Repository
@Profile("memory")
public class InMemoryDeliveryRepository implements DeliveryRepository {

  private final Map<Integer, Delivery> byId = new ConcurrentHashMap<>();
  private final Map<Integer, Integer> idByOrderId = new ConcurrentHashMap<>();
  private final AtomicInteger nextId = new AtomicInteger(1);

  @Override
  public synchronized Delivery save(Delivery delivery) {
    if (delivery.id() == null && idByOrderId.containsKey(delivery.orderId())) {
      throw new IllegalStateException("Delivery already exists for order #" + delivery.orderId());
    }
    int id = delivery.id() != null ? delivery.id() : nextId.getAndIncrement();
    Instant now = Instant.now();
    Delivery stored =
        new Delivery(
            id,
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
    byId.put(id, stored);
    idByOrderId.put(stored.orderId(), id);
    return stored;
  }

  @Override
  public Optional<Delivery> findById(int id) {
    return Optional.ofNullable(byId.get(id));
  }

  @Override
  public Optional<Delivery> findByOrderId(int orderId) {
    Integer id = idByOrderId.get(orderId);
    return id == null ? Optional.empty() : Optional.ofNullable(byId.get(id));
  }

  @Override
  public List<Delivery> findByStatus(DeliveryStatus status) {
    return byId.values().stream().filter(d -> d.status() == status).toList();
  }

  @Override
  public List<Delivery> findByBuyerOrSeller(int actorSellerId) {
    return byId.values().stream()
        .filter(d -> d.buyerId() == actorSellerId || d.sellerId() == actorSellerId)
        .sorted((a, b) -> Integer.compare(b.id(), a.id()))
        .toList();
  }
}
