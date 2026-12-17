package sos.whatsapp.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sos.whatsapp.config.WhatsAppProperties;

/**
 * Isolated Meta WhatsApp Cloud API webhook endpoint for verification (GET) and events (POST).
 */
@RestController
@RequestMapping("/webhooks/whatsapp")
public class WhatsAppWebhookController {

  private final WhatsAppProperties properties;
  private final WhatsAppSignatureVerifier signatureVerifier;
  private final WhatsAppWebhookProcessor webhookProcessor;
  private final ObjectMapper objectMapper;

  public WhatsAppWebhookController(
      WhatsAppProperties properties,
      WhatsAppSignatureVerifier signatureVerifier,
      WhatsAppWebhookProcessor webhookProcessor,
      ObjectMapper objectMapper) {
    this.properties = properties;
    this.signatureVerifier = signatureVerifier;
    this.webhookProcessor = webhookProcessor;
    this.objectMapper = objectMapper;
  }

  @GetMapping(produces = MediaType.TEXT_PLAIN_VALUE)
  public ResponseEntity<String> verifyWebhook(
      @RequestParam(name = "hub.mode", required = false) String mode,
      @RequestParam(name = "hub.verify_token", required = false) String verifyToken,
      @RequestParam(name = "hub.challenge", required = false) String challenge) {
    if (!properties.isEnabled() || !properties.hasWebhookVerifyConfig()) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Webhook verification unavailable.");
    }
    if (!"subscribe".equals(mode) || verifyToken == null || challenge == null) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Invalid verification parameters.");
    }

    boolean tokenMatches =
        MessageDigest.isEqual(
            verifyToken.getBytes(StandardCharsets.UTF_8),
            properties.getVerifyToken().getBytes(StandardCharsets.UTF_8));
    if (!tokenMatches) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Verification token mismatch.");
    }

    return ResponseEntity.ok(challenge);
  }

  @PostMapping
  public ResponseEntity<Map<String, Object>> receiveWebhook(
      @RequestBody(required = false) byte[] rawBody,
      @RequestHeader(name = "X-Hub-Signature-256", required = false) String signatureHeader) {
    if (!properties.isEnabled()) {
      return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
          .body(Map.of("detail", "WhatsApp integration is disabled."));
    }
    if (rawBody == null || rawBody.length == 0) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST)
          .body(Map.of("detail", "Empty webhook payload."));
    }
    if (!signatureVerifier.isValid(rawBody, signatureHeader)) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(Map.of("detail", "Invalid webhook signature."));
    }

    JsonNode root;
    try {
      root = objectMapper.readTree(rawBody);
    } catch (IOException ex) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST)
          .body(Map.of("detail", "Malformed JSON webhook payload."));
    }

    if (root == null || !validEnvelope(root)) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST)
          .body(Map.of("detail", "Invalid WhatsApp webhook payload structure."));
    }

    WhatsAppWebhookProcessor.WebhookProcessSummary summary = webhookProcessor.process(root);
    return ResponseEntity.ok(
        Map.of(
            "status", "received",
            "messages", summary.messagesProcessed(),
            "statuses", summary.statusesProcessed()));
  }

  // Validate the entire batch before any offer or delivery state is written.
  private boolean validEnvelope(JsonNode root) {
    String phoneId = properties.getPhoneNumberId();
    String business = properties.getBusinessAccountId();
    if (phoneId.isBlank() || !"whatsapp_business_account".equals(root.path("object").textValue())
        || !nonemptyArray(root.path("entry"))) return false;
    for (JsonNode entry : root.path("entry")) {
      if (!business.isBlank() && !business.equals(entry.path("id").textValue())) return false;
      if (!nonemptyArray(entry.path("changes"))) return false;
      for (JsonNode change : entry.path("changes")) {
        JsonNode value = change.path("value");
        if (!"messages".equals(change.path("field").textValue())
            || !phoneId.equals(value.path("metadata").path("phone_number_id").textValue())
            || (!value.has("messages") && !value.has("statuses"))) return false;
        if (value.has("messages") && !nonemptyArray(value.path("messages"))) return false;
        for (JsonNode msg : value.path("messages")) {
          if (!validId(msg.path("id")) || !msg.path("from").isTextual()
              || !msg.path("from").asText().matches("[1-9][0-9]{9,14}")
              || !msg.path("type").isTextual()
              || (msg.has("context") && !validId(msg.path("context").path("id")))
              || ("text".equals(msg.path("type").asText())
                  && !msg.path("text").path("body").isTextual())) return false;
        }
        if (value.has("statuses") && !nonemptyArray(value.path("statuses"))) return false;
        for (JsonNode status : value.path("statuses")) {
          if (!validId(status.path("id")) || !status.path("status").isTextual()) return false;
        }
      }
    }
    return true;
  }

  private boolean nonemptyArray(JsonNode node) {
    return node.isArray() && !node.isEmpty();
  }

  private boolean validId(JsonNode node) {
    return node.isTextual() && node.asText().matches("[!-~]{1,128}")
        && !"unknown".equalsIgnoreCase(node.asText());
  }
}
