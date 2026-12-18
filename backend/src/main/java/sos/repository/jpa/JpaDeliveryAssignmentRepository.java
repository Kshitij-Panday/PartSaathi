package sos.repository.jpa;

import java.time.Instant;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import sos.delivery.model.DeliveryAssignment;
import sos.delivery.repository.DeliveryAssignmentRepository;
import sos.repository.jpa.entity.DeliveryAssignmentEntity;

@Repository
@Profile("!memory")
public class JpaDeliveryAssignmentRepository implements DeliveryAssignmentRepository {

  private final SpringDataDeliveryAssignmentRepository repository;

  public JpaDeliveryAssignmentRepository(SpringDataDeliveryAssignmentRepository repository) {
    this.repository = repository;
  }

  @Override
  @Transactional
  public DeliveryAssignment save(DeliveryAssignment assignment) {
    Instant now = Instant.now();
    DeliveryAssignmentEntity entity =
        repository
            .findByDeliveryId(assignment.deliveryId())
            .map(
                existing -> {
                  existing.setRiderName(assignment.riderName());
                  existing.setVehicleType(assignment.vehicleType());
                  existing.setSimulatedRiderId(assignment.simulatedRiderId());
                  existing.setStatus(assignment.status());
                  existing.setUpdatedAt(assignment.updatedAt() != null ? assignment.updatedAt() : now);
                  return existing;
                })
            .orElseGet(
                () ->
                    new DeliveryAssignmentEntity(
                        assignment.deliveryId(),
                        assignment.riderName(),
                        assignment.vehicleType(),
                        assignment.simulatedRiderId(),
                        assignment.status(),
                        assignment.createdAt() != null ? assignment.createdAt() : now,
                        assignment.updatedAt() != null ? assignment.updatedAt() : now));
    return toDomain(repository.save(entity));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<DeliveryAssignment> findByDeliveryId(int deliveryId) {
    return repository.findByDeliveryId(deliveryId).map(this::toDomain);
  }

  @Override
  @Transactional
  public void deleteByDeliveryId(int deliveryId) {
    repository.deleteByDeliveryId(deliveryId);
  }

  private DeliveryAssignment toDomain(DeliveryAssignmentEntity e) {
    return new DeliveryAssignment(
        e.getId(),
        e.getDeliveryId(),
        e.getRiderName(),
        e.getVehicleType(),
        e.getSimulatedRiderId(),
        e.getStatus(),
        e.getCreatedAt(),
        e.getUpdatedAt());
  }
}
