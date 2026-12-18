package sos.delivery.repository;

import java.util.List;
import java.util.Optional;
import sos.delivery.model.DeliveryLocation;

public interface DeliveryLocationRepository {
  DeliveryLocation save(DeliveryLocation location);

  Optional<DeliveryLocation> findLatestByDeliveryId(int deliveryId);

  List<DeliveryLocation> findHistoryByDeliveryId(int deliveryId);
}
