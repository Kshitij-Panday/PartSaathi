package sos.delivery.provider;

import java.util.List;
import org.springframework.stereotype.Component;

/** Stable simulated assignment across refreshes and server restarts. */
@Component
public class SimulatedDeliveryProvider {
  public record DemoRider(String id, String name, String vehicle) {}

  private static final List<DemoRider> DEMO_RIDERS =
      List.of(
          new DemoRider("SIM-RDR-101", "Aarav Sharma", "Mini Tempo · MH-31-PS-4012"),
          new DemoRider("SIM-RDR-102", "Vikram Nair", "Two-Wheeler Express · MH-31-PS-8821"),
          new DemoRider("SIM-RDR-103", "Rohan Patil", "Cargo Van · MH-31-PS-2190"),
          new DemoRider("SIM-RDR-104", "Kiran Deshmukh", "Utility Pickup · MH-31-PS-6634"));

  public DemoRider assign(int orderId) {
    return DEMO_RIDERS.get(Math.floorMod(orderId, DEMO_RIDERS.size()));
  }
}
