package sos.delivery.provider;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Component;
import sos.delivery.model.DeliveryAssignmentStatus;

/**
 * Deterministic simulated logistics provider for hackathon demonstration.
 * Does not call external APIs (Porter, Borzo, Shiprocket) or create real bookings.
 */
@Component
public class SimulatedDeliveryProvider implements DeliveryProvider {

  public static final String PROVIDER_CODE = "SIMULATED_DEMO";

  private static final List<DemoRider> DEMO_RIDERS =
      List.of(
          new DemoRider("SIM-RDR-101", "Aarav Sharma", "Mini Tempo · MH-31-PS-4012"),
          new DemoRider("SIM-RDR-102", "Vikram Nair", "Two-Wheeler Express · MH-31-PS-8821"),
          new DemoRider("SIM-RDR-103", "Rohan Patil", "Cargo Van · MH-31-PS-2190"),
          new DemoRider("SIM-RDR-104", "Kiran Deshmukh", "Utility Pickup · MH-31-PS-6634"));

  @Override
  public String providerCode() {
    return PROVIDER_CODE;
  }

  @Override
  public boolean isSimulated() {
    return true;
  }

  @Override
  public ProviderQuote getQuote(ProviderQuoteRequest request) {
    return new ProviderQuote(PROVIDER_CODE, true, 18, "INR", 140.0);
  }

  @Override
  public ProviderBooking createBooking(ProviderBookingRequest request) {
    int idx = Math.floorMod(request.orderId() + request.deliveryId(), DEMO_RIDERS.size());
    DemoRider rider = DEMO_RIDERS.get(idx);
    return new ProviderBooking(
        PROVIDER_CODE,
        true,
        "SIM-BK-" + request.deliveryId(),
        rider.name(),
        rider.vehicle(),
        rider.id(),
        Instant.now().plus(18, ChronoUnit.MINUTES),
        DeliveryAssignmentStatus.ASSIGNED);
  }

  @Override
  public ProviderStatus getStatus(String externalBookingId) {
    return new ProviderStatus(externalBookingId, DeliveryAssignmentStatus.IN_TRANSIT, true);
  }

  @Override
  public void cancelBooking(String externalBookingId) {
    // No external booking exists in simulated mode.
  }

  private record DemoRider(String id, String name, String vehicle) {}
}
