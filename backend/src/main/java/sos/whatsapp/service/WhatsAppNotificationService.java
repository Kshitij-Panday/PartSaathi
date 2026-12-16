package sos.whatsapp.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import sos.whatsapp.config.WhatsAppProperties;

/**
 * Sends business-initiated WhatsApp template notifications to sellers with safe disabled mode
 * and per-(sosId, sellerId, waveNumber) deduplication.
 */
@Service
public class WhatsAppNotificationService {

  private static final Logger log = LoggerFactory.getLogger(WhatsAppNotificationService.class);

  private final WhatsAppProperties properties;
  private final WhatsAppClient whatsAppClient;
  private final Set<NotificationKey> sentNotifications = ConcurrentHashMap.newKeySet();

  public WhatsAppNotificationService(
      WhatsAppProperties properties, WhatsAppClient whatsAppClient) {
    this.properties = properties;
    this.whatsAppClient = whatsAppClient;
  }

  public WhatsAppSendResult sendSellerSosNotification(
      int sosId, int sellerId, int waveNumber, String recipientPhone, String partDescription) {
    if (!properties.isEnabled()) {
      return WhatsAppSendResult.skipped("WhatsApp integration is disabled.");
    }
    if (!properties.hasOutboundCredentials()) {
      log.warn(
          "Skipping WhatsApp notification for sosId={} sellerId={}: missing {}.",
          sosId,
          sellerId,
          String.join(", ", properties.missingOutboundFields()));
      return WhatsAppSendResult.skipped("WhatsApp outbound configuration is incomplete.");
    }

    String normalizedPhone = PhoneNumberNormalizer.normalize(recipientPhone);
    String sanitizedPart =
        partDescription == null || partDescription.isBlank()
            ? "Spare part"
            : partDescription.strip().replaceAll("\\s+", " ");

    NotificationKey key = new NotificationKey(sosId, sellerId, waveNumber);
    if (!sentNotifications.add(key)) {
      return WhatsAppSendResult.duplicateSkipped();
    }

    Map<String, Object> payload = buildTemplatePayload(normalizedPhone, sosId, sanitizedPart);
    WhatsAppSendResult result = whatsAppClient.sendTemplateMessage(payload);
    if (!result.sent()) {
      // Release dedup key only if sending failed so an explicit future retry isn't blocked.
      sentNotifications.remove(key);
    }
    return result;
  }

  Map<String, Object> buildTemplatePayload(String normalizedPhone, int sosId, String partText) {
    Map<String, Object> bodyComponent =
        Map.of(
            "type",
            "body",
            "parameters",
            List.of(
                Map.of("type", "text", "text", String.valueOf(sosId)),
                Map.of("type", "text", "text", partText)));

    Map<String, Object> template = new LinkedHashMap<>();
    template.put("name", properties.getNotificationTemplate());
    template.put("language", Map.of("code", properties.getTemplateLanguage()));
    template.put("components", List.of(bodyComponent));

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("messaging_product", "whatsapp");
    payload.put("recipient_type", "individual");
    payload.put("to", normalizedPhone);
    payload.put("type", "template");
    payload.put("template", template);
    return payload;
  }

  private record NotificationKey(int sosId, int sellerId, int waveNumber) {}
}
