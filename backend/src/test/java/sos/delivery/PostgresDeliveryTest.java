package sos.delivery;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import sos.delivery.service.SimulatedRiderService;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.model.Seller;
import sos.repository.InventoryRepository;
import sos.repository.SellerRepository;
import sos.repository.SosRequestRepository;
import sos.service.SosService;

/** Opt in only on a disposable database. Each service call uses its own real transaction. */
@SpringBootTest(properties = {"whatsapp.enabled=false", "hybrid.enabled=false"})
@EnabledIfEnvironmentVariable(named = "RUN_DISPOSABLE_DELIVERY_TESTS", matches = "true")
class PostgresDeliveryTest {
  @Autowired SosService sos;
  @Autowired SellerRepository sellers;
  @Autowired SosRequestRepository orders;
  @Autowired InventoryRepository inventory;
  @Autowired SimulatedRiderService simulation;

  @Test void lastUnitTriggersExactlyOneDeliveryAndFailedClaimRollsBack() {
    String part = "TEST" + System.currentTimeMillis() % 100000000;
    int buyer = sellers.save(new Seller(0, part+" buyer", "factory", 0,0,0,0)).getId();
    int seller = sellers.save(new Seller(0, part+" seller", "dealer", 2,0,0,0)).getId();
    int unrelated = sellers.save(new Seller(0, part+" other", "dealer", 3,2,3,1)).getId();
    var item = inventory.save(new InventoryItem(null, seller, null, part, part, "TESTCO",
        "Delivery fixture", PartCategory.OTHER, 1, 125.0, Map.of(), true, Instant.now()));

    int first = sos.createRequest(part, buyer).id();
    int second = sos.createRequest(part, buyer).id();
    sos.replyToRequest(first, seller, true, 125);
    sos.replyToRequest(second, seller, true, 130);
    assertNull(orders.findById(first).orElseThrow().getDeliveryStartedAt());
    var result = sos.acceptOffer(first, seller);
    assertEquals(seller, result.accepted());
    var winner = result.offers().stream().filter(o -> o.seller() == seller).findFirst().orElseThrow();
    assertEquals(part, winner.reservedPart().number());
    assertEquals("Delivery fixture", winner.reservedPart().description());
    assertEquals(125, winner.reply().price());
    var accepted = orders.findById(first).orElseThrow();
    assertNotNull(simulation.track(accepted, Instant.now()));
    assertEquals(0, inventory.findById(item.id()).orElseThrow().quantity());
    assertThrows(IllegalStateException.class, () -> sos.acceptOffer(first, seller));
    assertEquals(accepted.getDeliveryStartedAt(), orders.findById(first).orElseThrow().getDeliveryStartedAt());

    assertThrows(IllegalStateException.class, () -> sos.acceptOffer(second, seller));
    var failed = orders.findById(second).orElseThrow();
    assertNull(failed.getAcceptedSellerId());
    assertNull(failed.getDeliveryStartedAt());
    assertNull(simulation.track(failed, Instant.now()));
    assertEquals(0, inventory.findById(item.id()).orElseThrow().quantity());
    var bystander = sellers.findById(unrelated).orElseThrow();
    assertEquals(2, bystander.getHelped());
    assertEquals(3, bystander.getAsked());
    assertEquals(1, bystander.getTaken());
    assertEquals(1, sellers.findById(seller).orElseThrow().getHelped());
  }
}
