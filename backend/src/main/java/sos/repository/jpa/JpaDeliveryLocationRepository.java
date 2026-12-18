package sos.repository.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import sos.delivery.model.DeliveryLocation;
import sos.delivery.repository.DeliveryLocationRepository;
import sos.repository.jpa.entity.DeliveryLocationEntity;

@Repository
@Profile("!memory")
public class JpaDeliveryLocationRepository implements DeliveryLocationRepository {

  private final SpringDataDeliveryLocationRepository repository;

  public JpaDeliveryLocationRepository(SpringDataDeliveryLocationRepository repository) {
    this.repository = repository;
  }

  @Override
  @Transactional
  public DeliveryLocation save(DeliveryLocation location) {
    DeliveryLocationEntity entity =
        new DeliveryLocationEntity(
            location.deliveryId(),
            location.latitude(),
            location.longitude(),
            location.recordedAt() != null ? location.recordedAt() : Instant.now());
    return toDomain(repository.save(entity));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<DeliveryLocation> findLatestByDeliveryId(int deliveryId) {
    return repository
        .findTopByDeliveryIdOrderByRecordedAtDescIdDesc(deliveryId)
        .map(this::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public List<DeliveryLocation> findHistoryByDeliveryId(int deliveryId) {
    return repository.findByDeliveryIdOrderByRecordedAtAscIdAsc(deliveryId).stream()
        .map(this::toDomain)
        .toList();
  }

  private DeliveryLocation toDomain(DeliveryLocationEntity e) {
    return new DeliveryLocation(
        e.getId(), e.getDeliveryId(), e.getLatitude(), e.getLongitude(), e.getRecordedAt());
  }
}
