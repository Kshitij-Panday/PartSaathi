package sos.whatsapp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import sos.auth.VerifiedWhatsAppSuppliers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.when;
import java.util.Optional;
import sos.auth.Sessions;
import sos.repository.RequestSellerRepository;
import sos.service.MatchingService;
import sos.whatsapp.service.SosWaveUnlockedEvent;
import sos.whatsapp.service.WaveNotificationListener;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import sos.dto.response.OfferSummaryResponse;
import sos.dto.response.SosResponse;
import sos.model.InventoryItem;
import sos.model.PartCategory;
import sos.model.Seller;
import sos.model.SosRequest;
import sos.repository.InventoryRepository;
import sos.repository.OfferRepository;
import sos.repository.SellerRepository;
import sos.repository.SosRequestRepository;
import sos.service.OfferService;
import sos.service.SosService;
import sos.whatsapp.config.WhatsAppProperties;
import sos.whatsapp.model.InboundProcessingStatus;
import sos.whatsapp.model.WhatsAppNotificationRecord;
import sos.whatsapp.model.WhatsAppNotificationStatus;
import sos.whatsapp.reply.InboundSellerReplyParser;
import sos.whatsapp.reply.OfferRoutingWhatsAppReplyHandler;
import sos.whatsapp.repository.WhatsAppNotificationRepository;
import sos.whatsapp.repository.memory.InMemoryWhatsAppInboundMessageRepository;
import sos.whatsapp.service.SosWaveDispatchScheduler;
import sos.whatsapp.service.WhatsAppClient;
import sos.whatsapp.service.WhatsAppNotificationService;
import sos.whatsapp.service.WhatsAppSendResult;
import sos.whatsapp.webhook.WhatsAppSignatureVerifier;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("memory")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@TestPropertySource(
    properties = {
      "whatsapp.enabled=true",
      "whatsapp.access-token=mock-token",
      "whatsapp.phone-number-id=123456789",
      "whatsapp.verify-token=test-verify-token",
      "whatsapp.app-secret=test-app-secret"
    })
class WhatsAppW2IntegrationTest {

  private static final String APP_SECRET = "test-app-secret";

  @TestConfiguration
  static class MockWhatsAppClientConfig {
    @Bean
    @Primary
    StubWhatsAppClient stubWhatsAppClient() {
      return new StubWhatsAppClient();
    }
  }

  static class StubWhatsAppClient implements WhatsAppClient {
    final List<Map<String, Object>> payloads = new ArrayList<>();
    boolean failNext = false;
    boolean timeoutNext = false;
    int seq = 0;

    @Override
    public synchronized WhatsAppSendResult sendTemplateMessage(Map<String, Object> payload) {
      payloads.add(payload);
      if (timeoutNext) {
        timeoutNext = false;
        return WhatsAppSendResult.uncertain(
            "timeout", "Simulated timeout; delivery outcome uncertain.");
      }
      if (failNext) {
        failNext = false;
        return WhatsAppSendResult.failed("http_429", "Simulated explicit rejection");
      }
      seq++;
      return WhatsAppSendResult.sent("wamid.out." + seq);
    }

    synchronized void reset() {
      payloads.clear();
      failNext = false;
      timeoutNext = false;
    }
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private StubWhatsAppClient stubClient;
  @Autowired private SellerRepository sellerRepository;
  @Autowired private InventoryRepository inventoryRepository;
  @Autowired private SosRequestRepository sosRequestRepository;
  @Autowired private OfferRepository offerRepository;
  @Autowired private WhatsAppNotificationRepository notificationRepository;
  @Autowired private InMemoryWhatsAppInboundMessageRepository inboundRepository;
  @Autowired private SosService sosService;
  @Autowired private OfferService offerService;
  @Autowired private WhatsAppProperties properties;
  @Autowired private InboundSellerReplyParser replyParser;
  @Autowired private SosWaveDispatchScheduler waveDispatchScheduler;
  @Autowired private WhatsAppNotificationService notificationService;
  @Autowired private WaveNotificationListener waveNotificationListener;
  @Autowired private MatchingService matchingService;
  @Autowired private RequestSellerRepository requestSellerRepository;

  @MockitoBean private VerifiedWhatsAppSuppliers suppliers;

  @BeforeEach
  void setUp() {
    stubClient.reset();
    properties.setEnabled(true);
    // Assign verified test WhatsApp numbers to Seller 1 (Factory A) and Seller 2 (Dealer B); leave Seller 4 null.
    when(suppliers.configured()).thenReturn(true);
    for (int id : List.of(1, 2, 5, 6)) {
      String phone = "91987650000" + id;
      when(suppliers.phoneFor(id)).thenReturn(Optional.of(phone));
      when(suppliers.sellerFor(phone)).thenReturn(Optional.of(id));
    }
  }

  @Test
  void outboundWaveNotifiesConfiguredSellersOncePersistsWamidAndSkipsReadRefresh() throws Exception {
    SosResponse created = sosService.createRequest("Need 6205-2RS urgently", 3);
    SosRequest sos = sosRequestRepository.findById(created.id()).orElseThrow();

    // Seller 1 (exact, has phone) should be notified; Seller 4 (repair, no phone) skipped; Seller 2 (wave 1) has phone if in wave 1.
    List<WhatsAppNotificationRecord> s1Notifs =
        notificationRepository.findByRequestIdAndSellerId(sos.getId(), 1);
    assertEquals(1, s1Notifs.size());
    assertEquals(WhatsAppNotificationStatus.SENT, s1Notifs.get(0).status());
    String wamid = s1Notifs.get(0).outboundMessageId();
    assertTrue(wamid != null && wamid.startsWith("wamid.out."));

    // Seller 4 has no phone -> no notification record
    assertTrue(notificationRepository.findByRequestIdAndSellerId(sos.getId(), 4).isEmpty());

    int sendsAfterCreate = stubClient.payloads.size();

    // Reading / refreshing GET /sos/{id} must NEVER send another WhatsApp message
    mockMvc.perform(get("/sos/" + sos.getId())
        .sessionAttr("account", new Sessions.User("buyer", "buyer", 3))).andExpect(status().isOk());
    assertEquals(sendsAfterCreate, stubClient.payloads.size());
  }

  @Test
  void failedMetaApiCallDoesNotCreateFalseSentRecordAndDisabledSendsNothing() {
    stubClient.failNext = true;
    SosResponse failedSos = sosService.createRequest("Need 6205-2RS urgently", 3);
    List<WhatsAppNotificationRecord> notifs =
        notificationRepository.findByRequestIdAndSellerId(failedSos.id(), 1);
    assertEquals(1, notifs.size());
    assertEquals(WhatsAppNotificationStatus.FAILED, notifs.get(0).status());
    assertNull(notifs.get(0).outboundMessageId());

    // Disabled integration sends nothing
    stubClient.reset();
    properties.setEnabled(false);
    sosService.createRequest("Need 6205-2RS urgently", 3);
    assertTrue(stubClient.payloads.isEmpty());
  }

  @Test
  void replyViaContextWamidCreatesOfferVisibleToBuyerAndBlocksCrossSellerSpoofing() throws Exception {
    SosResponse created = sosService.createRequest("Need 6205-2RS urgently", 3);
    String s1Wamid =
        notificationRepository.findByRequestIdAndSellerId(created.id(), 1).get(0).outboundMessageId();

    // Cross-seller spoofing: Seller 2 tries to reply to Seller 1's outbound WAMID -> rejected
    postWebhookText("919876500002", "wamid.spoof.1", "YES 400", s1Wamid);
    assertEquals(InboundProcessingStatus.IGNORED, inboundRepository.getStatus("wamid.spoof.1"));
    assertTrue(offerRepository.findByRequestIdAndSellerId(created.id(), 2).isEmpty());

    // Legitimate Seller 1 reply via context.id -> creates offer and exposes it on GET /sos/{id}
    postWebhookText("919876500001", "wamid.valid.1", "YES 500", s1Wamid);
    assertEquals(InboundProcessingStatus.PROCESSED, inboundRepository.getStatus("wamid.valid.1"));

    SosResponse updated = sosService.getStatus(created.id());
    OfferSummaryResponse s1Offer =
        updated.offers().stream().filter(o -> o.seller() == 1).findFirst().orElseThrow();
    assertTrue(s1Offer.reply().yes());
    assertEquals(500.0, s1Offer.reply().price());
  }

  @Test
  void replyViaExplicitPublicRefSupportsYesWithPriceAndNoAndRejectsYesWithoutPrice() throws Exception {
    SosResponse created = sosService.createRequest("Need 6205-2RS urgently", 3);
    SosRequest sos = sosRequestRepository.findById(created.id()).orElseThrow();
    String publicRef = sos.getPublicRef();

    // YES without price -> rejected
    postWebhookText("919876500001", "wamid.noprice.1", "YES #" + publicRef, null);
    assertEquals(InboundProcessingStatus.IGNORED, inboundRepository.getStatus("wamid.noprice.1"));
    assertTrue(offerRepository.findByRequestIdAndSellerId(created.id(), 1).isEmpty());

    // YES 500 #PS-XXXX -> creates offer
    postWebhookText("919876500001", "wamid.yesref.1", "YES 500 #" + publicRef, null);
    assertEquals(InboundProcessingStatus.PROCESSED, inboundRepository.getStatus("wamid.yesref.1"));
    assertEquals(500.0, offerRepository.findByRequestIdAndSellerId(created.id(), 1).orElseThrow().price());

    // NO #PS-XXXX from Seller 2 -> records negative response
    postWebhookText("919876500002", "wamid.noref.1", "NO #" + publicRef, null);
    assertEquals(InboundProcessingStatus.PROCESSED, inboundRepository.getStatus("wamid.noref.1"));
    assertFalse(offerRepository.findByRequestIdAndSellerId(created.id(), 2).orElseThrow().yes());
  }

  @Test
  void rejectsUnknownPhoneUnknownWamidUncorrelatedReplyAndClosedSos() throws Exception {
    SosResponse created = sosService.createRequest("Need 6205-2RS urgently", 3);
    SosRequest sos = sosRequestRepository.findById(created.id()).orElseThrow();
    String s1Wamid =
        notificationRepository.findByRequestIdAndSellerId(created.id(), 1).get(0).outboundMessageId();

    // Unknown phone
    postWebhookText("919999999999", "wamid.unknownphone.1", "YES 500 #" + sos.getPublicRef(), null);
    assertEquals(InboundProcessingStatus.IGNORED, inboundRepository.getStatus("wamid.unknownphone.1"));

    // Unknown context WAMID
    postWebhookText("919876500001", "wamid.unknownctx.1", "YES 500", "wamid.does.not.exist");
    assertEquals(InboundProcessingStatus.IGNORED, inboundRepository.getStatus("wamid.unknownctx.1"));

    // Uncorrelated reply (no context.id and no #PS-XXXX, even though Seller 1 has an active SOS)
    postWebhookText("919876500001", "wamid.uncorr.1", "YES 500", null);
    assertEquals(InboundProcessingStatus.IGNORED, inboundRepository.getStatus("wamid.uncorr.1"));

    // Accept Seller 1 offer, then Seller 2 tries to reply to the closed SOS -> rejected
    postWebhookText("919876500001", "wamid.accept.1", "YES 480", s1Wamid);
    mockMvc.perform(post("/sos/" + created.id() + "/accept/1")
        .header("X-PartSaathi", "1").sessionAttr("account", new Sessions.User("buyer", "buyer", 3))).andExpect(status().isOk());

    postWebhookText("919876500002", "wamid.closed.1", "YES 450 #" + sos.getPublicRef(), null);
    assertEquals(InboundProcessingStatus.IGNORED, inboundRepository.getStatus("wamid.closed.1"));
  }

  @Test
  void unapprovedEquivalentSellerCannotReplyViaWhatsApp() throws Exception {
    // Seller 5 has 6205-ZZ (unapproved equivalent for 6205-2RS)

    SosResponse created = sosService.createRequest("Need 6205-2RS urgently", 3);
    SosRequest sos = sosRequestRepository.findById(created.id()).orElseThrow();

    postWebhookText("919876500005", "wamid.unapproved.5", "YES 410 #" + sos.getPublicRef(), null);
    assertEquals(InboundProcessingStatus.IGNORED, inboundRepository.getStatus("wamid.unapproved.5"));
    assertTrue(offerRepository.findByRequestIdAndSellerId(created.id(), 5).isEmpty());
  }

  @Test
  void duplicateAndConcurrentInboundWamidsAreIdempotentAndFailuresCanRetry() throws Exception {
    SosResponse created = sosService.createRequest("Need 6205-2RS urgently", 3);
    String s1Wamid =
        notificationRepository.findByRequestIdAndSellerId(created.id(), 1).get(0).outboundMessageId();

    // Concurrent duplicate webhook deliveries for the same inbound WAMID
    ExecutorService pool = Executors.newFixedThreadPool(4);
    CountDownLatch ready = new CountDownLatch(4);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<?>> futures = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      futures.add(
          pool.submit(
              () -> {
                ready.countDown();
                start.await();
                postWebhookText("919876500001", "wamid.concurrent.1", "YES 515", s1Wamid);
                return null;
              }));
    }
    ready.await();
    start.countDown();
    for (Future<?> f : futures) {
      f.get();
    }
    pool.shutdown();

    assertEquals(InboundProcessingStatus.PROCESSED, inboundRepository.getStatus("wamid.concurrent.1"));
    assertEquals(1, offerRepository.findByRequestId(created.id()).size());

    // Failure & safe retry test using a failing OfferService wrapper
    OfferService failingOfferService =
        new OfferService(null, null, null, null, null) {
          @Override
          public void submitReply(int requestId, int sellerId, boolean yes, double price) {
            throw new IllegalArgumentException("Simulated transient DB failure");
          }
        };
    OfferRoutingWhatsAppReplyHandler failingHandler =
        new OfferRoutingWhatsAppReplyHandler(
            inboundRepository,
            notificationRepository,
            suppliers,
            sosRequestRepository,
            failingOfferService, properties, matchingService, requestSellerRepository);

    assertThrows(
        IllegalArgumentException.class,
        () ->
            failingHandler.routeInboundReply(
                "919876500001", replyParser.parse("YES 530"), "wamid.retry.1", s1Wamid));
    assertEquals(InboundProcessingStatus.FAILED, inboundRepository.getStatus("wamid.retry.1"));

    // Retry with the real handler succeeds
    postWebhookText("919876500001", "wamid.retry.1", "YES 530", s1Wamid);
    assertEquals(InboundProcessingStatus.PROCESSED, inboundRepository.getStatus("wamid.retry.1"));
    assertEquals(530.0, offerRepository.findByRequestIdAndSellerId(created.id(), 1).orElseThrow().price());
  }

  private void postWebhookText(String from, String waMessageId, String body, String replyToWamid)
      throws Exception {
    String contextBlock =
        replyToWamid == null ? "" : String.format(", \"context\": { \"id\": \"%s\" }", replyToWamid);
    String payload =
        String.format(
            """
            {
              "object": "whatsapp_business_account",
              "entry": [
                {
                  "id": "123",
                  "changes": [
                    {
                      "field": "messages",
                      "value": {
                        "metadata": {"phone_number_id":"123456789"},
                        "messages": [
                          {
                            "id": "%s",
                            "from": "%s",
                            "type": "text",
                            "text": { "body": "%s" }%s
                          }
                        ]
                      }
                    }
                  ]
                }
              ]
            }
            """,
            waMessageId, from, body, contextBlock);
    byte[] raw = payload.getBytes(StandardCharsets.UTF_8);
    String signature = WhatsAppSignatureVerifier.signForTest(raw, APP_SECRET);

    mockMvc
        .perform(
            post("/webhooks/whatsapp")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Hub-Signature-256", signature)
                .content(raw))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("received"));
  }

  @Test
  void wave2AndRepeatedSchedulerTicksDispatchEachWaveOnce() {
    Seller s6 =
        sellerRepository.save(
            new Seller(
                6,
                "Factory F",
                "factory",
                10,
                0,
                0,
                0,
                java.util.Set.of("6205-2RS")));
    inventoryRepository.save(
        new InventoryItem(
            null,
            s6.getId(),
            s6.getName(),
            "6205-2RS",
            "6205-2RS",
            "SKF",
            "Deep groove ball bearing",
            PartCategory.BEARING,
            2,
            450.0,
            Map.of(),
            true,
            null));

    SosResponse created = sosService.createRequest("Need 6205-2RS urgently", 3);
    SosRequest sos = sosRequestRepository.findById(created.id()).orElseThrow();

    // Wave 1: Seller 1, Seller 4 (no phone), Seller 2 notified; Seller 6 not yet unlocked.
    assertEquals(1, notificationRepository.findByRequestIdAndSellerId(sos.getId(), 1).size());
    assertEquals(1, notificationRepository.findByRequestIdAndSellerId(sos.getId(), 2).size());
    assertTrue(notificationRepository.findByRequestIdAndSellerId(sos.getId(), 6).isEmpty());
    int afterWave1Sends = stubClient.payloads.size();

    // Tick before 30s -> still Wave 1, zero new sends
    waveDispatchScheduler.dispatchEligibleWaves(sos.getStartTimeMillis() + 5_000L);
    assertEquals(afterWave1Sends, stubClient.payloads.size());

    // Tick after 30s -> Wave 2 unlocks Seller 6 once, without re-sending Wave 1
    waveDispatchScheduler.dispatchEligibleWaves(sos.getStartTimeMillis() + 31_000L);
    List<WhatsAppNotificationRecord> s6Notifs =
        notificationRepository.findByRequestIdAndSellerId(sos.getId(), 6);
    assertEquals(1, s6Notifs.size());
    assertEquals(2, s6Notifs.get(0).waveNumber());
    assertEquals(WhatsAppNotificationStatus.SENT, s6Notifs.get(0).status());
    assertEquals(afterWave1Sends + 1, stubClient.payloads.size());

    // Repeated tick -> idempotent, no duplicate Wave 2 sends
    waveDispatchScheduler.dispatchEligibleWaves(sos.getStartTimeMillis() + 36_000L);
    assertEquals(afterWave1Sends + 1, stubClient.payloads.size());
  }

  @Test
  void timeoutRecordsUncertainStatusAndIsNotBlindlyRetried() {
    stubClient.timeoutNext = true;
    WhatsAppSendResult first =
        notificationService.sendSellerSosNotification(
            99, "PS-TIME", 1, 1, "+91 98765 00001", "6205-2RS");
    assertTrue(first.uncertain());
    assertFalse(first.sent());

    WhatsAppNotificationRecord record =
        notificationRepository.findByRequestIdAndSellerId(99, 1).get(0);
    assertEquals(WhatsAppNotificationStatus.UNCERTAIN, record.status());
    assertNull(record.outboundMessageId());

    // Must not blindly retry an UNCERTAIN notification
    WhatsAppSendResult retry =
        notificationService.sendSellerSosNotification(
            99, "PS-TIME", 1, 1, "+91 98765 00001", "6205-2RS");
    assertTrue(retry.duplicate());
    assertTrue(retry.skipped());
    assertEquals(1, stubClient.payloads.size());
  }

  @Test
  void onlyOneConcurrentCallerCanClaimFailedOutboundNotification() throws Exception {
    assertTrue(notificationRepository.tryClaimForSend(200, 1, 1));
    notificationRepository.markFailed(200, 1, 1);

    int threads = 4;
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    CountDownLatch startGate = new CountDownLatch(1);
    List<Future<Boolean>> futures = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      futures.add(
          pool.submit(
              () -> {
                startGate.await();
                return notificationRepository.tryClaimForSend(200, 1, 1);
              }));
    }
    startGate.countDown();

    int claimedCount = 0;
    for (Future<Boolean> f : futures) {
      if (Boolean.TRUE.equals(f.get())) {
        claimedCount++;
      }
    }
    pool.shutdownNow();
    assertEquals(1, claimedCount);
  }

  @Test
  void onlyOneConcurrentCallerCanReclaimFailedInboundMessage() throws Exception {
    String wamid = "wamid.failed.race";
    assertTrue(inboundRepository.tryClaimInbound(wamid));
    inboundRepository.markFailed(wamid, "transient failure");

    int threads = 4;
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    CountDownLatch startGate = new CountDownLatch(1);
    List<Future<Boolean>> futures = new ArrayList<>();
    for (int i = 0; i < threads; i++) {
      futures.add(
          pool.submit(
              () -> {
                startGate.await();
                return inboundRepository.tryClaimInbound(wamid);
              }));
    }
    startGate.countDown();

    int claimedCount = 0;
    for (Future<Boolean> f : futures) {
      if (Boolean.TRUE.equals(f.get())) {
        claimedCount++;
      }
    }
    pool.shutdownNow();
    assertEquals(1, claimedCount);
  }

  @Test
  void acceptedSosDoesNotReceiveStaleWaveNotifications() {
    SosResponse created = sosService.createRequest("Need 6205-2RS urgently", 3);
    SosRequest sos = sosRequestRepository.findById(created.id()).orElseThrow();
    offerService.submitReply(sos.getId(), 1, true, 420.0);
    offerService.acceptOffer(sos.getId(), 1);

    stubClient.payloads.clear();
    waveDispatchScheduler.dispatchEligibleWaves(sos.getStartTimeMillis() + 60_000L);
    assertEquals(0, stubClient.payloads.size());

    // Even if an event was already queued before acceptance, listener must skip closed SOS.
    waveNotificationListener.onWaveUnlocked(
        new SosWaveUnlockedEvent(sos.getId(), sos.getPublicRef(), sos.getPart(), 2, List.of(2)));
    assertEquals(0, stubClient.payloads.size());
  }

  @Test
  void schedulerExceptionOnOneSosDoesNotBlockOtherOpenSosRequests() {
    SosResponse sos1 = sosService.createRequest("Need 6205-2RS urgently", 3);
    SosResponse sos2 = sosService.createRequest("Need 6205-2RS urgently", 3);

    List<SosWaveUnlockedEvent> published = new ArrayList<>();
    ApplicationEventPublisher recordingPublisher =
        event -> {
          if (event instanceof SosWaveUnlockedEvent waveEvent) {
            published.add(waveEvent);
          }
        };
    RequestSellerRepository failingFirstSosRepo =
        new sos.repository.memory.InMemoryRequestSellerRepository() {
          @Override public void markUnlocked(int requestId, java.util.Collection<Integer> sellerIds) {
            if (requestId == sos1.id()) {
              throw new RuntimeException("Simulated failure on SOS 1");
            }
            requestSellerRepository.markUnlocked(requestId, sellerIds);
          }
        };

    SosWaveDispatchScheduler isolatedScheduler =
        new SosWaveDispatchScheduler(
            properties,
            sosRequestRepository,
            matchingService,
            failingFirstSosRepo,
            recordingPublisher);

    isolatedScheduler.dispatchEligibleWaves(System.currentTimeMillis() + 60_000L);
    assertTrue(published.stream().anyMatch(e -> e.sosId() == sos2.id()));
    assertFalse(published.stream().anyMatch(e -> e.sosId() == sos1.id()));
  }

  @Test
  void outOfOrderDeliveryCallbacksDoNotRegressStatus() {
    WhatsAppSendResult first =
        notificationService.sendSellerSosNotification(
            301, "PS-MONO1", 1, 1, "+91 98765 00001", "6205-2RS");
    assertTrue(first.sent());
    String wamid1 = first.messageId();

    notificationRepository.updateDeliveryStatus(wamid1, WhatsAppNotificationStatus.READ);
    notificationRepository.updateDeliveryStatus(wamid1, WhatsAppNotificationStatus.DELIVERED);
    notificationRepository.updateDeliveryStatus(wamid1, WhatsAppNotificationStatus.SENT);
    notificationRepository.updateDeliveryStatus(wamid1, WhatsAppNotificationStatus.FAILED);
    assertEquals(
        WhatsAppNotificationStatus.READ,
        notificationRepository.findByOutboundMessageId(wamid1).orElseThrow().status());

    WhatsAppSendResult second =
        notificationService.sendSellerSosNotification(
            302, "PS-MONO2", 1, 1, "+91 98765 00001", "6205-2RS");
    assertTrue(second.sent());
    String wamid2 = second.messageId();

    notificationRepository.updateDeliveryStatus(wamid2, WhatsAppNotificationStatus.DELIVERED);
    notificationRepository.updateDeliveryStatus(wamid2, WhatsAppNotificationStatus.SENT);
    assertEquals(
        WhatsAppNotificationStatus.DELIVERED,
        notificationRepository.findByOutboundMessageId(wamid2).orElseThrow().status());

    notificationRepository.updateDeliveryStatus(wamid2, WhatsAppNotificationStatus.READ);
    assertEquals(
        WhatsAppNotificationStatus.READ,
        notificationRepository.findByOutboundMessageId(wamid2).orElseThrow().status());
  }

  @Test
  void contextCannotOverrideAnotherReferenceOrNumericId() throws Exception {
    int first = sosService.createRequest("6205-2RS", 3).id();
    int second = sosService.createRequest("6205-2RS", 3).id();
    String context = notificationRepository.findByRequestIdAndSellerId(first, 1).get(0).outboundMessageId();
    String ref = sosRequestRepository.findById(second).orElseThrow().getPublicRef();
    postWebhookText("919876500001", "wamid.conflict", "YES 400 " + ref, context);
    postWebhookText("919876500001", "wamid.numeric", "SOS 1 YES 400", context);
    postWebhookText("919876500001", "wamid.ambiguous", "YES 400", null);
    assertTrue(offerRepository.findByRequestId(first).isEmpty());
    assertTrue(offerRepository.findByRequestId(second).isEmpty());
    postWebhookText("919876500001", "wamid.correct", "YES " + ref + " 410", null);
    assertEquals(410, offerRepository.findByRequestIdAndSellerId(second, 1).orElseThrow().price());
  }

  @Test
  void disabledHistoricalAndExpiredRequestsAreNeverBroadcastOrAnswered() throws Exception {
    properties.setEnabled(false);
    int historical = sosService.createRequest("6205-2RS", 3).id();
    assertNull(sosRequestRepository.findById(historical).orElseThrow().getPublicRef());
    properties.setEnabled(true);
    waveDispatchScheduler.dispatchEligibleWaves(System.currentTimeMillis());
    assertTrue(stubClient.payloads.isEmpty());
    int current = sosService.createRequest("6205-2RS", 3).id();
    String ref = sosRequestRepository.findById(current).orElseThrow().getPublicRef();
    properties.setRequestWindow(java.time.Duration.ZERO);
    postWebhookText("919876500001", "wamid.expired", "YES 450 " + ref, null);
    assertTrue(offerRepository.findByRequestId(current).isEmpty());
  }

  @Test
  void failedNotificationIsNotAuthorityAndRetriesAreBounded() throws Exception {
    stubClient.failNext = true;
    int id = sosService.createRequest("6205-2RS", 3).id();
    String ref = sosRequestRepository.findById(id).orElseThrow().getPublicRef();
    postWebhookText("919876500001", "wamid.failed", "NO " + ref, null);
    assertTrue(offerRepository.findByRequestId(id).isEmpty());
    int sends = stubClient.payloads.size();
    for (int i = 0; i < 5; ++i) {
      stubClient.failNext = true;
      waveDispatchScheduler.dispatchEligibleWaves(System.currentTimeMillis());
    }
    assertEquals(sends + 2, stubClient.payloads.size());
    assertFalse(notificationRepository.tryClaimForSend(id, 1, 2));
  }

  @Test
  void acceptedWithoutMessageIdIsUncertainAndCannotBeResent() {
    WhatsAppNotificationService service = new WhatsAppNotificationService(
        properties, payload -> WhatsAppSendResult.sent(null), notificationRepository);
    assertTrue(service.sendSellerSosNotification(700, "PS-ABCD", 1, 1, "919876500001", "part").uncertain());
    assertFalse(notificationRepository.tryClaimForSend(700, 1, 1));
    assertTrue(service.sendSellerSosNotification(701, null, 1, 1, "919876500001", "part").skipped());
  }
}
