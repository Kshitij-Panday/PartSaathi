package sos.delivery.repository.memory;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.delivery.model.DeliveryAssignment;
import sos.delivery.repository.DeliveryAssignmentRepository;

@Repository
@Profile("memory")
public class InMemoryDeliveryAssignmentRepository implements DeliveryAssignmentRepository {

  private final Map<Integer, DeliveryAssignment> byDeliveryId = new ConcurrentHashMap<>();
  private final AtomicInteger nextId = new AtomicInteger(1);

  @Override
  public synchronized DeliveryAssignment save(DeliveryAssignment assignment) {
    DeliveryAssignment existing = byDeliveryId.get(assignment.deliveryId());
    int id =
        assignment.id() != null
            ? assignment.id()
            : (existing != null ? existing.id() : nextId.getAndIncrement());
    Instant now = Instant.now();
    DeliveryAssignment stored =
        new DeliveryAssignment(
            id,
            assignment.deliveryId(),
            assignment.riderName(),
            assignment.vehicleType(),
            assignment.simulatedRiderId(),
            assignment.status(),
            assignment.createdAt() != null
                ? assignment.createdAt()
                : (existing != null ? existing.createdAt() : now),
            assignment.updatedAt() != null ? assignment.updatedAt() : now);
    byDeliveryId.put(stored.deliveryId(), stored);
    return stored;
  }

  @Override
  public Optional<DeliveryAssignment> findByDeliveryId(int deliveryId) {
    return Optional.ofNullable(byDeliveryId.get(deliveryId));
  }

  @Override
  public void deleteByDeliveryId(int deliveryId) {
    byDeliveryId.remove(deliveryId);
  }
}
