package sos.repository.jpa;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import sos.repository.jpa.entity.DeliveryAssignmentEntity;

interface SpringDataDeliveryAssignmentRepository
    extends JpaRepository<DeliveryAssignmentEntity, Integer> {
  Optional<DeliveryAssignmentEntity> findByDeliveryId(int deliveryId);

  void deleteByDeliveryId(int deliveryId);
}
