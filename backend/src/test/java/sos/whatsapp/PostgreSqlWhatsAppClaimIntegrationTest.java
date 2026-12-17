package sos.whatsapp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import sos.whatsapp.model.WhatsAppNotificationStatus;
import sos.whatsapp.repository.WhatsAppInboundMessageRepository;
import sos.whatsapp.repository.WhatsAppNotificationRepository;

/**
 * Real PostgreSQL integration tests exercising JPA transactions, ON CONFLICT DO
 * NOTHING initial claims, atomic FAILED retry claims, and concurrent PostgreSQL connections.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "RUN_POSTGRES_TESTS", matches = "true")
class PostgreSqlWhatsAppClaimIntegrationTest {

  private static final AtomicInteger SEQ = new AtomicInteger(-1_000_000);

  @Autowired private WhatsAppNotificationRepository notificationRepository;
  @Autowired private WhatsAppInboundMessageRepository inboundRepository;
  @Autowired private JdbcTemplate jdbcTemplate;

  private final List<Integer> createdRequestIds = new ArrayList<>();
  private final List<String> createdInboundWamids = new ArrayList<>();

  @AfterEach
  void cleanUpTestRows() {
    for (Integer reqId : createdRequestIds) {
      jdbcTemplate.update("DELETE FROM whatsapp_notifications WHERE request_id = ?", reqId);
    }
    createdRequestIds.clear();
    for (String wamid : createdInboundWamids) {
      jdbcTemplate.update("DELETE FROM whatsapp_inbound_messages WHERE wa_message_id = ?", wamid);
    }
    createdInboundWamids.clear();
  }

  private int nextRequestId() {
    int id = SEQ.incrementAndGet() + (int) (System.currentTimeMillis() % 100_000);
    createdRequestIds.add(id);
    return id;
  }

  private String nextWamid(String prefix) {
    String wamid = prefix + "." + UUID.randomUUID();
    createdInboundWamids.add(wamid);
    return wamid;
  }

  @Test
  void firstAndDuplicateOutboundClaimWorkWithoutRollbackException() {
    int reqId = nextRequestId();
    assertTrue(notificationRepository.tryClaimForSend(reqId, 1, 1));
    assertFalse(notificationRepository.tryClaimForSend(reqId, 1, 1));

    String wamid = "pg.out." + UUID.randomUUID();
    notificationRepository.markSent(reqId, 1, 1, wamid);
    assertFalse(notificationRepository.tryClaimForSend(reqId, 1, 1));

    notificationRepository.updateDeliveryStatus(wamid, WhatsAppNotificationStatus.READ);
    notificationRepository.updateDeliveryStatus(wamid, WhatsAppNotificationStatus.DELIVERED);
    notificationRepository.updateDeliveryStatus(wamid, WhatsAppNotificationStatus.SENT);
    assertEquals(
        WhatsAppNotificationStatus.READ,
        notificationRepository.findByOutboundMessageId(wamid).orElseThrow().status());
  }

  @Test
  void firstAndDuplicateInboundClaimWorkWithoutRollbackException() {
    String wamid = nextWamid("pg.in.dup");
    assertTrue(inboundRepository.tryClaimInbound(wamid));
    assertFalse(inboundRepository.tryClaimInbound(wamid));

    inboundRepository.markProcessed(wamid, 1, 1);
    assertFalse(inboundRepository.tryClaimInbound(wamid));
  }

  @Test
  void concurrentInitialOutboundClaimsAllowOnlyOneWinner() throws Exception {
    int reqId = nextRequestId();
    int winners = runConcurrent(() -> notificationRepository.tryClaimForSend(reqId, 1, 1), 4);
    assertEquals(1, winners);
  }

  @Test
  void concurrentFailedOutboundRetryClaimsAllowOnlyOneWinner() throws Exception {
    int reqId = nextRequestId();
    assertTrue(notificationRepository.tryClaimForSend(reqId, 1, 1));
    notificationRepository.markFailed(reqId, 1, 1);

    int winners = runConcurrent(() -> notificationRepository.tryClaimForSend(reqId, 1, 1), 4);
    assertEquals(1, winners);
  }

  @Test
  void concurrentInitialInboundClaimsAllowOnlyOneWinner() throws Exception {
    String wamid = nextWamid("pg.in.race");
    int winners = runConcurrent(() -> inboundRepository.tryClaimInbound(wamid), 4);
    assertEquals(1, winners);
  }

  @Test
  void concurrentFailedInboundRetryClaimsAllowOnlyOneWinner() throws Exception {
    String wamid = nextWamid("pg.in.retry");
    assertTrue(inboundRepository.tryClaimInbound(wamid));
    inboundRepository.markFailed(wamid, "transient failure");

    int winners = runConcurrent(() -> inboundRepository.tryClaimInbound(wamid), 4);
    assertEquals(1, winners);
  }

  private int runConcurrent(java.util.concurrent.Callable<Boolean> task, int threads)
      throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    CountDownLatch startGate = new CountDownLatch(1);
    List<Future<Boolean>> futures = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      futures.add(
          pool.submit(
              () -> {
                startGate.await();
                return task.call();
              }));
    }
    startGate.countDown();

    int winners = 0;
    for (Future<Boolean> future : futures) {
      if (Boolean.TRUE.equals(future.get())) {
        winners++;
      }
    }
    pool.shutdownNow();
    return winners;
  }

  @Test
  void failedRetriesStopAtThreeAndReorderedWavesCannotResend() {
    int id = nextRequestId();
    for (int attempt = 1; attempt <= 3; attempt++) {
      assertTrue(notificationRepository.tryClaimForSend(id, 1, 1));
      notificationRepository.markFailed(id, 1, 1);
    }
    assertFalse(notificationRepository.tryClaimForSend(id, 1, 1));
    assertFalse(notificationRepository.tryClaimForSend(id, 1, 2));
  }

  @Autowired private org.springframework.transaction.support.TransactionTemplate transactions;

  @Test
  void rollbackReleasesClaimForRetry() {
    String id = nextWamid("pg.rollback");
    transactions.executeWithoutResult(tx -> {
      assertTrue(inboundRepository.tryClaimInbound(id));
      inboundRepository.markProcessed(id, 1, 1);
      tx.setRollbackOnly();
    });
    assertTrue(inboundRepository.tryClaimInbound(id));
  }
}
