package sos.dto.response;

import java.time.Instant;
import java.util.List;

public record DeliveryTrackingResponse(
    DeliveryResponse delivery,
    DeliveryLocationPoint currentLocation,
    List<DeliveryLocationPoint> routeHistory,
    boolean trackingActive,
    String providerDisclosure) {

  public record DeliveryLocationPoint(double latitude, double longitude, Instant recordedAt) {}
}
