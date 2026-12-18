package sos.repository.jpa;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import sos.repository.jpa.entity.DeliveryLocationEntity;

interface SpringDataDeliveryLocationRepository
    extends JpaRepository<DeliveryLocationEntity, Integer> {
  Optional<DeliveryLocationEntity> findTopByDeliveryIdOrderByRecordedAtDescIdDesc(int deliveryId);

  List<DeliveryLocationEntity> findByDeliveryIdOrderByRecordedAtAscIdAsc(int deliveryId);
}
