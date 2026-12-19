package sos.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import sos.dto.request.CreateInventoryRequest;
import sos.dto.request.UpdateInventoryRequest;
import sos.repository.SosMatchRepository;

@SpringBootTest
@ActiveProfiles("memory")
class OfferAcceptanceTest {
  @Autowired InventoryService inventory;
  @Autowired SosService sos;
  @Autowired SosMatchRepository matches;

  private int stock(String part, int quantity) {
    return inventory.createItem(
        new CreateInventoryRequest(1, part, null, null, null, quantity, null, null)).id();
  }

  private int quote(String part) {
    int id = sos.createRequest(part, 3).id();
    sos.replyToRequest(id, 1, true, 125);
    return id;
  }

  private void assertOpen(int request) {
    assertNull(sos.getStatus(request).accepted());
    assertFalse(matches.findByRequestIdAndSellerId(request, 1).orElseThrow().stockReserved());
  }

  @Test
  void renamedStockCannotFulfillTheOldOffer() {
    int item = stock("OLD-PART", 1);
    int request = quote("OLD-PART");
    inventory.updateItem(item,
        new UpdateInventoryRequest("NEW-PART", null, null, null, null, null, null, null));
    assertThrows(IllegalStateException.class, () -> sos.acceptOffer(request, 1));
    assertOpen(request);
    assertEquals(1, inventory.getItemById(item).quantity());
  }

  @Test
  void inactiveStockLeavesRequestOpenAndCanBeRetriedAfterReactivation() {
    int item = stock("INACTIVE-PART", 1);
    int request = quote("INACTIVE-PART");
    inventory.deactivateItem(item);
    assertThrows(IllegalStateException.class, () -> sos.acceptOffer(request, 1));
    assertOpen(request);
    inventory.updateItem(item,
        new UpdateInventoryRequest(null, null, null, null, null, null, null, true));
    assertEquals(1, sos.acceptOffer(request, 1).accepted());
    assertTrue(matches.findByRequestIdAndSellerId(request, 1).orElseThrow().stockReserved());
    assertEquals(0, inventory.getItemById(item).quantity());
  }

  @Test
  void competingRequestsForOneUnitLeaveTheOtherRequestOpen() throws Exception {
    int item = stock("LAST-PART", 1);
    int first = quote("LAST-PART");
    int second = quote("LAST-PART");
    int winner = race(first, second);
    assertOpen(winner == first ? second : first);
    assertEquals(0, inventory.getItemById(item).quantity());
  }

  @Test
  void concurrentAcceptanceOfOneRequestConsumesOnlyOneUnit() throws Exception {
    int item = stock("DUPLICATE-PART", 2);
    int request = quote("DUPLICATE-PART");
    assertEquals(request, race(request, request));
    assertEquals(1, inventory.getItemById(item).quantity());
  }

  private int race(int first, int second) throws Exception {
    var start = new CyclicBarrier(2);
    try (var pool = Executors.newFixedThreadPool(2)) {
      var a = pool.submit(acceptAtBarrier(start, first));
      var b = pool.submit(acceptAtBarrier(start, second));
      var results = List.of(a.get(5, TimeUnit.SECONDS), b.get(5, TimeUnit.SECONDS));
      assertEquals(1, results.stream().filter(id -> id != 0).count());
      int winner = results.stream().filter(id -> id != 0).findFirst().orElseThrow();
      assertEquals(1, sos.getStatus(winner).accepted());
      assertTrue(matches.findByRequestIdAndSellerId(winner, 1).orElseThrow().stockReserved());
      return winner;
    }
  }

  private Callable<Integer> acceptAtBarrier(CyclicBarrier start, int id) {
    return () -> {
      start.await(5, TimeUnit.SECONDS);
      try {
        sos.acceptOffer(id, 1);
        return id;
      } catch (IllegalStateException e) {
        return 0;
      }
    };
  }

  @Test
  void repairNeedsNoStock() {
    int request = sos.createRequest("REPAIR-ONLY", 3).id();
    sos.replyToRequest(request, 4, true, 50);
    var result = sos.acceptOffer(request, 4);
    assertEquals(4, result.accepted());
    assertTrue(result.offers().stream().allMatch(o -> o.reservedPart() == null));
    assertFalse(matches.findByRequestIdAndSellerId(request, 4).orElseThrow().stockReserved());
  }
}
