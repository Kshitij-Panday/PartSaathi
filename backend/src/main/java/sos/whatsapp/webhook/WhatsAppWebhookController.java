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

    if (root == null || !root.isObject() || !root.has("entry")) {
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
}
