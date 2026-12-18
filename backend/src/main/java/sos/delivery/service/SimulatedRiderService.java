package sos.delivery.service;

import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import sos.delivery.provider.SimulatedDeliveryProvider;
import sos.delivery.provider.SimulatedDeliveryProvider.DemoRider;
import sos.model.SosRequest;

/** Read-only simulation. A committed reservation and its timestamp are the only source of truth. */
@Service
public class SimulatedRiderService {
  private static final int PICKUP_SECONDS = 12;
  private static final int TRAVEL_SECONDS = 40;
  private static final int ARRIVAL = PICKUP_SECONDS + TRAVEL_SECONDS;
  private final SimulatedDeliveryProvider provider;

  public SimulatedRiderService(SimulatedDeliveryProvider provider) {
    this.provider = provider;
  }

  public record Point(double lat, double lng) {}
  public record Tracking(int orderId, String part, DemoRider rider, String status,
      Point pickup, Point destination, double progress, int etaSeconds, boolean simulated) {}

  // PR #10's synthetic Hingna MIDC and MIHAN demo hubs, offset by the participant IDs.
  private Point hub(int id, boolean buyer) {
    double offset = (id % 5) * 0.0025;
    return new Point((buyer ? 21.0890 : 21.1245) + offset, (buyer ? 79.0480 : 78.9845) + offset);
  }

  public Tracking track(SosRequest order, Instant now) {
    Integer seller = order.getAcceptedSellerId();
    if (seller == null || order.getDeliveryStartedAt() == null
        || order.getQueue().stream().noneMatch(m -> m.sellerId() == seller && m.stockReserved())) {
      return null; // Open, historic or repair-only order.
    }
    long elapsed = Math.max(0, Duration.between(order.getDeliveryStartedAt(), now).toSeconds());
    String status;
    if (elapsed < 4) status = "PICKUP_PENDING";
    else if (elapsed < 8) status = "READY_FOR_PICKUP";
    else if (elapsed < PICKUP_SECONDS) status = "PICKED_UP";
    else if (elapsed < ARRIVAL) status = "IN_TRANSIT";
    else if (elapsed < ARRIVAL + 4) status = "ARRIVED";
    else status = "DELIVERED";

    double progress = Math.clamp((elapsed - PICKUP_SECONDS) / (double) TRAVEL_SECONDS, 0, 1);
    return new Tracking(order.getId(), order.getPart(), provider.assign(order.getId()), status,
        hub(seller, false), hub(order.getBuyerId(), true), progress,
        (int) Math.max(0, ARRIVAL - elapsed), true);
  }
}
