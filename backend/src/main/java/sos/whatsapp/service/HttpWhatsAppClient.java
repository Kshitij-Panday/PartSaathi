package sos.whatsapp.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import sos.whatsapp.config.WhatsAppProperties;

/**
 * Official Meta Graph API HTTP client using Java 21 HttpClient with bounded timeouts and no retries.
 */
@Component
public class HttpWhatsAppClient implements WhatsAppClient {

  private static final Logger log = LoggerFactory.getLogger(HttpWhatsAppClient.class);

  private final HttpClient httpClient;
  private final ObjectMapper objectMapper;
  private final WhatsAppProperties properties;

  public HttpWhatsAppClient(
      HttpClient httpClient, ObjectMapper objectMapper, WhatsAppProperties properties) {
    this.httpClient = httpClient;
    this.objectMapper = objectMapper;
    this.properties = properties;
  }

  @Override
  public WhatsAppSendResult sendTemplateMessage(Map<String, Object> payload) {
    String jsonBody;
    try {
      jsonBody = objectMapper.writeValueAsString(payload);
    } catch (JsonProcessingException ex) {
      return WhatsAppSendResult.failed("serialization_error", "Failed to serialize WhatsApp template payload.");
    }

    URI endpoint =
        URI.create(
            String.format(
                "%s/%s/%s/messages",
                properties.getGraphApiBaseUrl(),
                properties.getApiVersion(),
                properties.getPhoneNumberId()));

    HttpRequest request =
        HttpRequest.newBuilder(endpoint)
            .timeout(Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer " + properties.getAccessToken())
            .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
            .build();

    try {
      HttpResponse<String> response =
          httpClient.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() >= 200 && response.statusCode() < 300) {
        String messageId = extractMessageId(response.body());
        log.info("WhatsApp template request returned HTTP {}.", response.statusCode());
        return WhatsAppSendResult.sent(messageId);
      }
      log.warn("WhatsApp Cloud API returned HTTP {}.", response.statusCode());
      if (response.statusCode() >= 500 || response.statusCode() == 408) {
        return WhatsAppSendResult.uncertain("http_" + response.statusCode(), "Unknown delivery outcome.");
      }
      return WhatsAppSendResult.failed(
          "http_" + response.statusCode(),
          "Meta Cloud API rejected the request with HTTP " + response.statusCode() + ".");
    } catch (HttpTimeoutException ex) {
      log.warn("WhatsApp Cloud API request timed out; outcome uncertain.");
      return WhatsAppSendResult.uncertain(
          "timeout", "WhatsApp request timed out; delivery outcome is uncertain.");
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      log.warn("WhatsApp Cloud API request interrupted.");
      return WhatsAppSendResult.uncertain(
          "interrupted", "WhatsApp request was interrupted; delivery outcome is uncertain.");
    } catch (IOException ex) {
      log.warn("WhatsApp Cloud API request failed: {}", ex.getClass().getSimpleName());
      return WhatsAppSendResult.uncertain("network_error", "Failed to reach Meta WhatsApp Cloud API.");
    }
  }

  private String extractMessageId(String body) {
    if (body == null || body.isBlank()) {
      return null;
    }
    try {
      JsonNode root = objectMapper.readTree(body);
      JsonNode messages = root.path("messages");
      if (messages.isArray() && !messages.isEmpty()) {
        String id = messages.get(0).path("id").textValue();
        return id == null || id.isBlank() ? null : id;
      }
    } catch (JsonProcessingException ignored) {
      // Non-JSON or unexpected 2xx body; return null messageId.
    }
    return null;
  }
}
