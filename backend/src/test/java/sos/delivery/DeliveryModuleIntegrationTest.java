package sos.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import sos.auth.Sessions;
import sos.delivery.model.Delivery;
import sos.delivery.model.DeliveryMethod;
import sos.delivery.model.DeliveryStatus;
import sos.delivery.repository.DeliveryRepository;
import sos.delivery.service.DeliveryOtpService;
import sos.delivery.service.SimulatedRiderService;
import sos.model.Seller;
import sos.repository.SellerRepository;
import sos.service.OfferService;
import sos.service.SosService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("memory")
@DirtiesContext(classMode = ClassMode.AFTER_EACH_TEST_METHOD)
class DeliveryModuleIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private ObjectMapper json;
  @Autowired private SosService sosService;
  @Autowired private OfferService offerService;
  @Autowired private SellerRepository sellerRepository;
  @Autowired private DeliveryRepository deliveryRepository;
  @Autowired private SimulatedRiderService simulatedRiderService;
  @Autowired private DeliveryOtpService otpService;

  private MockHttpSession sessionFor(String username, String role, int sellerId) {
    MockHttpSession session = new MockHttpSession();
    session.setAttribute("account", new Sessions.User(username, role, sellerId));
    return session;
  }

  private int createAcceptedOrder(int buyerId, int sellerId, String part) {
    var sos = sosService.createRequest("Need " + part + " urgently", buyerId);
    offerService.submitReply(sos.id(), sellerId, true, 480.0);
    offerService.acceptOffer(sos.id(), sellerId);
    return sos.id();
  }

  @Test
  void endToEndThirdPartyDeliveryWithSimulatedRiderAndOtp() throws Exception {
    int orderId = createAcceptedOrder(3, 1, "6205-2RS");
    MockHttpSession buyerSession = sessionFor("buyer3", "buyer", 3);
    MockHttpSession sellerSession = sessionFor("seller1", "supplier", 1);

    // Unauthenticated access rejected
    mvc.perform(get("/api/deliveries/order/" + orderId)).andExpect(status().isUnauthorized());

    // Create THIRD_PARTY delivery
    MvcResult createdRes =
        mvc.perform(
                post("/api/deliveries/" + orderId + "/create")
                    .session(buyerSession)
                    .header("X-PartSaathi", "1")
                    .contentType("application/json")
                    .content("{\"method\":\"THIRD_PARTY\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.method").value("THIRD_PARTY"))
            .andExpect(jsonPath("$.status").value("PICKUP_PENDING"))
            .andExpect(jsonPath("$.simulated").value(true))
            .andExpect(jsonPath("$.assignment.riderName").isNotEmpty())
            .andReturn();

    int deliveryId = json.readTree(createdRes.getResponse().getContentAsByteArray()).get("id").asInt();

    // Duplicate delivery creation prevented
    mvc.perform(
            post("/api/deliveries/" + orderId + "/create")
                .session(buyerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{}"))
        .andExpect(status().isConflict());

    // Seller marks READY_FOR_PICKUP (generates OTP)
    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/pickup-ready")
                .session(sellerSession)
                .header("X-PartSaathi", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("READY_FOR_PICKUP"))
        .andExpect(jsonPath("$.otpRequired").value(true));

    // Fetch dev OTP (buyer only; seller forbidden)
    mvc.perform(get("/api/deliveries/" + deliveryId + "/dev-otp").session(sellerSession))
        .andExpect(status().isForbidden());
    MvcResult otpRes =
        mvc.perform(get("/api/deliveries/" + deliveryId + "/dev-otp").session(buyerSession))
            .andExpect(status().isOk())
            .andReturn();
    String otp = json.readTree(otpRes.getResponse().getContentAsByteArray()).get("otp").asText();
    assertTrue(otp.matches("\\d{4}"));

    // Confirm pickup & start transit
    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/confirm-pickup")
                .session(sellerSession)
                .header("X-PartSaathi", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PICKED_UP"));

    mvc.perform(
            patch("/api/deliveries/" + deliveryId + "/status")
                .session(sellerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"status\":\"IN_TRANSIT\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("IN_TRANSIT"));

    // Advance simulated rider until ARRIVED
    for (int i = 0; i < SimulatedRiderService.TOTAL_ROUTE_STEPS; i++) {
      simulatedRiderService.advanceSingleDelivery(deliveryId);
    }

    mvc.perform(get("/api/deliveries/" + deliveryId + "/tracking").session(buyerSession))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.delivery.status").value("ARRIVED"))
        .andExpect(jsonPath("$.trackingActive").value(false));

    // Unauthorized seller cannot confirm delivery with OTP
    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/confirm-delivery")
                .session(sellerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"otp\":\"" + otp + "\"}"))
        .andExpect(status().isForbidden());

    // Buyer confirms with valid OTP -> DELIVERED
    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/confirm-delivery")
                .session(buyerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"otp\":\"" + otp + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DELIVERED"))
        .andExpect(jsonPath("$.otpVerified").value(true));

    // OTP reuse rejected
    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/confirm-delivery")
                .session(buyerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"otp\":\"" + otp + "\"}"))
        .andExpect(status().isConflict());
  }

  @Test
  void buyerPickupHasNoRiderAndCompletesViaOtp() throws Exception {
    int orderId = createAcceptedOrder(3, 1, "6205-2RS");
    MockHttpSession buyerSession = sessionFor("buyer3", "buyer", 3);
    MockHttpSession sellerSession = sessionFor("seller1", "supplier", 1);

    MvcResult created =
        mvc.perform(
                post("/api/deliveries/" + orderId + "/create")
                    .session(buyerSession)
                    .header("X-PartSaathi", "1")
                    .contentType("application/json")
                    .content("{\"method\":\"BUYER_PICKUP\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.method").value("BUYER_PICKUP"))
            .andExpect(jsonPath("$.simulated").value(false))
            .andReturn();

    JsonNode createdNode = json.readTree(created.getResponse().getContentAsByteArray());
    assertTrue(createdNode.get("assignment").isNull());
    int deliveryId = createdNode.get("id").asInt();

    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/pickup-ready")
                .session(sellerSession)
                .header("X-PartSaathi", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("READY_FOR_PICKUP"));

    String otp =
        json.readTree(
                mvc.perform(get("/api/deliveries/" + deliveryId + "/dev-otp").session(buyerSession))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsByteArray())
            .get("otp")
            .asText();

    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/confirm-delivery")
                .session(buyerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"otp\":\"" + otp + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DELIVERED"));
  }

  @Test
  void sellerDeliverySupportsIndependentProgressAndOtp() throws Exception {
    int orderId = createAcceptedOrder(3, 1, "6205-2RS");
    MockHttpSession buyerSession = sessionFor("buyer3", "buyer", 3);
    MockHttpSession sellerSession = sessionFor("seller1", "supplier", 1);

    int deliveryId =
        json.readTree(
                mvc.perform(
                        post("/api/deliveries/" + orderId + "/create")
                            .session(buyerSession)
                            .header("X-PartSaathi", "1")
                            .contentType("application/json")
                            .content("{\"method\":\"SELLER_DELIVERY\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.method").value("SELLER_DELIVERY"))
                    .andReturn()
                    .getResponse()
                    .getContentAsByteArray())
            .get("id")
            .asInt();

    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/pickup-ready")
                .session(sellerSession)
                .header("X-PartSaathi", "1"))
        .andExpect(status().isOk());
    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/confirm-pickup")
                .session(sellerSession)
                .header("X-PartSaathi", "1"))
        .andExpect(status().isOk());
    mvc.perform(
            patch("/api/deliveries/" + deliveryId + "/status")
                .session(sellerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"status\":\"IN_TRANSIT\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("IN_TRANSIT"));

    String otp =
        json.readTree(
                mvc.perform(get("/api/deliveries/" + deliveryId + "/dev-otp").session(buyerSession))
                    .andReturn()
                    .getResponse()
                    .getContentAsByteArray())
            .get("otp")
            .asText();

    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/confirm-delivery")
                .session(buyerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"otp\":\"" + otp + "\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DELIVERED"));
  }

  @Test
  void invalidTransitionsAndDeliveredBypassAreRejected() throws Exception {
    int orderId = createAcceptedOrder(3, 1, "6205-2RS");
    MockHttpSession buyerSession = sessionFor("buyer3", "buyer", 3);
    MockHttpSession sellerSession = sessionFor("seller1", "supplier", 1);

    int deliveryId =
        json.readTree(
                mvc.perform(
                        post("/api/deliveries/" + orderId + "/create")
                            .session(buyerSession)
                            .header("X-PartSaathi", "1")
                            .contentType("application/json")
                            .content("{}"))
                    .andReturn()
                    .getResponse()
                    .getContentAsByteArray())
            .get("id")
            .asInt();

    // Cannot skip directly from PICKUP_PENDING to IN_TRANSIT
    mvc.perform(
            patch("/api/deliveries/" + deliveryId + "/status")
                .session(sellerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"status\":\"IN_TRANSIT\"}"))
        .andExpect(status().isConflict());

    // Cannot bypass OTP by PATCHing DELIVERED directly
    mvc.perform(
            patch("/api/deliveries/" + deliveryId + "/status")
                .session(buyerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"status\":\"DELIVERED\"}"))
        .andExpect(status().isBadRequest());

    // Cancel delivery and verify it cannot restart
    mvc.perform(
            patch("/api/deliveries/" + deliveryId + "/status")
                .session(buyerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"status\":\"CANCELLED\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));

    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/pickup-ready")
                .session(sellerSession)
                .header("X-PartSaathi", "1"))
        .andExpect(status().isConflict());
  }

  @Test
  void otpAttemptLimitAndExpiryAreEnforced() throws Exception {
    int orderId = createAcceptedOrder(3, 1, "6205-2RS");
    MockHttpSession buyerSession = sessionFor("buyer3", "buyer", 3);
    MockHttpSession sellerSession = sessionFor("seller1", "supplier", 1);

    int deliveryId =
        json.readTree(
                mvc.perform(
                        post("/api/deliveries/" + orderId + "/create")
                            .session(buyerSession)
                            .header("X-PartSaathi", "1")
                            .contentType("application/json")
                            .content("{\"method\":\"BUYER_PICKUP\"}"))
                    .andReturn()
                    .getResponse()
                    .getContentAsByteArray())
            .get("id")
            .asInt();

    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/pickup-ready")
                .session(sellerSession)
                .header("X-PartSaathi", "1"))
        .andExpect(status().isOk());

    String realOtp =
        json.readTree(
                mvc.perform(get("/api/deliveries/" + deliveryId + "/dev-otp").session(buyerSession))
                    .andReturn()
                    .getResponse()
                    .getContentAsByteArray())
            .get("otp")
            .asText();
    String wrongOtp = "0000".equals(realOtp) ? "9999" : "0000";

    for (int i = 0; i < DeliveryOtpService.MAX_ATTEMPTS; i++) {
      mvc.perform(
              post("/api/deliveries/" + deliveryId + "/confirm-delivery")
                  .session(buyerSession)
                  .header("X-PartSaathi", "1")
                  .contentType("application/json")
                  .content("{\"otp\":\"" + wrongOtp + "\"}"))
          .andExpect(status().isBadRequest());
    }

    // 6th attempt fails with 409 even with the correct OTP
    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/confirm-delivery")
                .session(buyerSession)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"otp\":\"" + realOtp + "\"}"))
        .andExpect(status().isConflict());

    // Direct expiry verification
    Delivery stored = deliveryRepository.findById(deliveryId).orElseThrow();
    Delivery expired =
        new Delivery(
            stored.id(),
            stored.orderId(),
            stored.publicRef(),
            stored.partDescription(),
            stored.buyerId(),
            stored.sellerId(),
            stored.method(),
            stored.status(),
            stored.pickupAddress(),
            stored.destinationAddress(),
            stored.pickupLat(),
            stored.pickupLng(),
            stored.destinationLat(),
            stored.destinationLng(),
            stored.providerType(),
            stored.estimatedArrivalAt(),
            stored.otpHash(),
            Instant.now().minus(1, ChronoUnit.MINUTES),
            0,
            false,
            stored.createdAt(),
            stored.updatedAt());
    assertThrows(
        IllegalStateException.class,
        () -> otpService.verifyOrThrow(expired, realOtp, Instant.now()));
  }

  @Test
  void multipleSimultaneousSimulatedDeliveriesRemainIndependent() throws Exception {
    sellerRepository.save(new Seller(6, "Factory F", "factory", 8, 5, 6, 1, "6304-ZZ"));
    int order1 = createAcceptedOrder(3, 1, "6205-2RS");
    int order2 = createAcceptedOrder(5, 2, "B-42 BELT");

    MockHttpSession buyer3 = sessionFor("buyer3", "buyer", 3);
    MockHttpSession seller1 = sessionFor("seller1", "supplier", 1);
    MockHttpSession buyer5 = sessionFor("buyer5", "buyer", 5);
    MockHttpSession seller2 = sessionFor("seller2", "supplier", 2);

    int d1 =
        json.readTree(
                mvc.perform(
                        post("/api/deliveries/" + order1 + "/create")
                            .session(buyer3)
                            .header("X-PartSaathi", "1")
                            .contentType("application/json")
                            .content("{}"))
                    .andReturn()
                    .getResponse()
                    .getContentAsByteArray())
            .get("id")
            .asInt();

    int d2 =
        json.readTree(
                mvc.perform(
                        post("/api/deliveries/" + order2 + "/create")
                            .session(buyer5)
                            .header("X-PartSaathi", "1")
                            .contentType("application/json")
                            .content("{}"))
                    .andReturn()
                    .getResponse()
                    .getContentAsByteArray())
            .get("id")
            .asInt();

    // Start transit on both
    for (var entry : new Object[][] {{d1, seller1}, {d2, seller2}}) {
      int id = (int) entry[0];
      MockHttpSession s = (MockHttpSession) entry[1];
      mvc.perform(post("/api/deliveries/" + id + "/pickup-ready").session(s).header("X-PartSaathi", "1"));
      mvc.perform(post("/api/deliveries/" + id + "/confirm-pickup").session(s).header("X-PartSaathi", "1"));
      mvc.perform(
          patch("/api/deliveries/" + id + "/status")
              .session(s)
              .header("X-PartSaathi", "1")
              .contentType("application/json")
              .content("{\"status\":\"IN_TRANSIT\"}"));
    }

    // Cancel d1; d2 must keep advancing while d1 stops
    mvc.perform(
            patch("/api/deliveries/" + d1 + "/status")
                .session(buyer3)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"status\":\"CANCELLED\"}"))
        .andExpect(status().isOk());

    assertNull(simulatedRiderService.advanceSingleDelivery(d1));
    assertNotNull(simulatedRiderService.advanceSingleDelivery(d2));
    assertEquals(DeliveryStatus.CANCELLED, deliveryRepository.findById(d1).orElseThrow().status());
    assertFalse(deliveryRepository.findById(d2).orElseThrow().status().isTerminal());
  }

  @Test
  void crossAccountAndRoleAuthorizationAndDisabledDevOtpAreEnforced() throws Exception {
    int orderId = createAcceptedOrder(3, 1, "6205-2RS");
    MockHttpSession buyer3 = sessionFor("buyer3", "buyer", 3);
    MockHttpSession otherBuyer = sessionFor("buyer5", "buyer", 5);
    MockHttpSession otherSeller = sessionFor("seller2", "supplier", 2);
    MockHttpSession tech = sessionFor("tech1", "technician", 0);

    MvcResult createdRes =
        mvc.perform(
                post("/api/deliveries/" + orderId + "/create")
                    .session(buyer3)
                    .header("X-PartSaathi", "1")
                    .contentType("application/json")
                    .content("{}"))
            .andExpect(status().isOk())
            .andReturn();
    JsonNode created = json.readTree(createdRes.getResponse().getContentAsByteArray());
    int deliveryId = created.get("id").asInt();

    // Verify Nagpur industrial-area demo coordinates & simulated labels
    assertTrue(created.get("pickupLat").asDouble() > 21.0 && created.get("pickupLat").asDouble() < 21.3);
    assertTrue(created.get("pickupLng").asDouble() > 78.9 && created.get("pickupLng").asDouble() < 79.2);
    assertTrue(created.get("pickupAddress").asText().contains("Simulated Demo"));

    // Unrelated buyer, unrelated supplier, and technician cannot access or mutate this delivery
    mvc.perform(get("/api/deliveries/" + deliveryId).session(otherBuyer)).andExpect(status().isForbidden());
    mvc.perform(get("/api/deliveries/" + deliveryId + "/tracking").session(otherBuyer)).andExpect(status().isForbidden());
    mvc.perform(get("/api/deliveries/" + deliveryId).session(otherSeller)).andExpect(status().isForbidden());
    mvc.perform(get("/api/deliveries").session(tech)).andExpect(status().isForbidden());

    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/pickup-ready")
                .session(otherSeller)
                .header("X-PartSaathi", "1"))
        .andExpect(status().isForbidden());
    mvc.perform(
            post("/api/deliveries/" + deliveryId + "/confirm-pickup")
                .session(otherBuyer)
                .header("X-PartSaathi", "1"))
        .andExpect(status().isForbidden());
    mvc.perform(
            patch("/api/deliveries/" + deliveryId + "/status")
                .session(otherSeller)
                .header("X-PartSaathi", "1")
                .contentType("application/json")
                .content("{\"status\":\"CANCELLED\"}"))
        .andExpect(status().isForbidden());

    // Dev OTP disabled mode check
    DeliveryOtpService prodOtpService = new DeliveryOtpService(false);
    assertFalse(prodOtpService.isDevOtpEnabled());
  }
}
