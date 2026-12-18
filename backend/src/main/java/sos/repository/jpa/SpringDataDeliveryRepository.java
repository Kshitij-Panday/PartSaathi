package sos.repository.jpa;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import sos.delivery.model.DeliveryStatus;
import sos.repository.jpa.entity.DeliveryEntity;

interface SpringDataDeliveryRepository extends JpaRepository<DeliveryEntity, Integer> {
  Optional<DeliveryEntity> findByOrderId(int orderId);

  List<DeliveryEntity> findByStatus(DeliveryStatus status);

  List<DeliveryEntity> findByBuyerIdOrSellerIdOrderByIdDesc(int buyerId, int sellerId);
}
