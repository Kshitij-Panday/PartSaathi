package sos.delivery.repository;

import java.util.Optional;
import sos.delivery.model.DeliveryAssignment;

public interface DeliveryAssignmentRepository {
  DeliveryAssignment save(DeliveryAssignment assignment);

  Optional<DeliveryAssignment> findByDeliveryId(int deliveryId);

  void deleteByDeliveryId(int deliveryId);
}
