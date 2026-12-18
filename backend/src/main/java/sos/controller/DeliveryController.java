package sos.controller;

import java.time.Instant;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import sos.auth.Sessions;
import sos.delivery.service.SimulatedRiderService;
import sos.delivery.service.SimulatedRiderService.Tracking;
import sos.repository.SosRequestRepository;

@RestController
@RequestMapping("/api/deliveries")
public class DeliveryController {
  private final SosRequestRepository orders;
  private final SimulatedRiderService simulation;

  public DeliveryController(SosRequestRepository orders, SimulatedRiderService simulation) {
    this.orders = orders;
    this.simulation = simulation;
  }

  @GetMapping("/order/{id}")
  public ResponseEntity<Tracking> getByOrder(@PathVariable int id, @RequestAttribute("actor") Sessions.User actor) {
    var order = orders.findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    boolean owner = "buyer".equals(actor.role()) && actor.sellerId() == order.getBuyerId();
    boolean assigned = "supplier".equals(actor.role())
        && Objects.equals(actor.sellerId(), order.getAcceptedSellerId());
    if (!owner && !assigned) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    var tracking = simulation.track(order, Instant.now());
    return tracking == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(tracking);
  }
}
