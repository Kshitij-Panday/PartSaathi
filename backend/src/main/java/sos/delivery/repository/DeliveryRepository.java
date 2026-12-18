package sos.delivery.repository;

import java.util.List;
import java.util.Optional;
import sos.delivery.model.Delivery;
import sos.delivery.model.DeliveryStatus;

public interface DeliveryRepository {
  Delivery save(Delivery delivery);

  Optional<Delivery> findById(int id);

  Optional<Delivery> findByOrderId(int orderId);

  List<Delivery> findByStatus(DeliveryStatus status);

  List<Delivery> findByBuyerOrSeller(int actorSellerId);
}
