package sos.delivery;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import sos.delivery.provider.SimulatedDeliveryProvider;
import sos.delivery.service.SimulatedRiderService;
import sos.model.Match;
import sos.model.SosRequest;

class SimulatedRiderServiceTest {
  private final SimulatedRiderService service = new SimulatedRiderService(new SimulatedDeliveryProvider());
  private final Instant start = Instant.parse("2026-12-01T12:00:00Z");
  private final Match exact = new Match(2, "exact", 1);

  private SosRequest order(Integer seller, Match match, Instant timestamp) {
    return new SosRequest(12, null, "TEST1", 1, 0L, seller, List.of(match), timestamp);
  }

  @Test void noTrackingForOpenHistoricRepairOrUnreservedOrders() {
    assertNull(service.track(order(null, exact, null), start));
    assertNull(service.track(order(2, exact.withStockReserved(), null), start));
    assertNull(service.track(order(2, new Match(2, "repair", 1), null), start));
    assertNull(service.track(order(2, exact, start), start));
    assertNull(service.track(order(3, exact.withStockReserved(), start), start));
  }

  @Test void stableRiderAndTimeBasedProgressEvenAfterInactivity() {
    var order = order(2, exact.withStockReserved(), start);
    var assigned = service.track(order, start);
    assertEquals("PICKUP_PENDING", assigned.status());
    assertEquals("READY_FOR_PICKUP", service.track(order, start.plusSeconds(4)).status());
    assertEquals("PICKED_UP", service.track(order, start.plusSeconds(8)).status());
    var moving = service.track(order, start.plusSeconds(32));
    assertEquals("IN_TRANSIT", moving.status());
    assertEquals(0.5, moving.progress());
    assertEquals(20, moving.etaSeconds());
    assertEquals("ARRIVED", service.track(order, start.plusSeconds(52)).status());
    var done = service.track(order, start.plusSeconds(3600));
    assertEquals("DELIVERED", done.status());
    assertEquals(1.0, done.progress());
    assertEquals(0, done.etaSeconds());
    assertEquals(assigned.rider(), done.rider());
  }
}
