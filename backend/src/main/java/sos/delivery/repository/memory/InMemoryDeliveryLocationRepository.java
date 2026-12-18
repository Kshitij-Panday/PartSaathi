package sos.delivery.repository.memory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.delivery.model.DeliveryLocation;
import sos.delivery.repository.DeliveryLocationRepository;

@Repository
@Profile("memory")
public class InMemoryDeliveryLocationRepository implements DeliveryLocationRepository {

  private final Map<Integer, List<DeliveryLocation>> byDeliveryId = new ConcurrentHashMap<>();
  private final AtomicInteger nextId = new AtomicInteger(1);

  @Override
  public synchronized DeliveryLocation save(DeliveryLocation location) {
    int id = location.id() != null ? location.id() : nextId.getAndIncrement();
    DeliveryLocation stored =
        new DeliveryLocation(
            id,
            location.deliveryId(),
            location.latitude(),
            location.longitude(),
            location.recordedAt() != null ? location.recordedAt() : Instant.now());
    byDeliveryId.computeIfAbsent(stored.deliveryId(), k -> new ArrayList<>()).add(stored);
    return stored;
  }

  @Override
  public synchronized Optional<DeliveryLocation> findLatestByDeliveryId(int deliveryId) {
    List<DeliveryLocation> list = byDeliveryId.get(deliveryId);
    if (list == null || list.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(list.get(list.size() - 1));
  }

  @Override
  public synchronized List<DeliveryLocation> findHistoryByDeliveryId(int deliveryId) {
    List<DeliveryLocation> list = byDeliveryId.get(deliveryId);
    if (list == null || list.isEmpty()) {
      return List.of();
    }
    return Collections.unmodifiableList(new ArrayList<>(list));
  }
}
