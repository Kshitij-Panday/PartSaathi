package sos.whatsapp.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import sos.whatsapp.config.WhatsAppProperties;
import sos.whatsapp.repository.WhatsAppNotificationRepository;

/**
 * Sends business-initiated WhatsApp template notifications to sellers with safe disabled mode,
 * durable per-(sosId, sellerId, waveNumber) deduplication, and persistent WAMID tracking.
 */
@Service
public class WhatsAppNotificationService {

  private static final Logger log = LoggerFactory.getLogger(WhatsAppNotificationService.class);

  private final WhatsAppProperties properties;
  private final WhatsAppClient whatsAppClient;
  private final WhatsAppNotificationRepository notificationRepository;

  public WhatsAppNotificationService(
      WhatsAppProperties properties,
      WhatsAppClient whatsAppClient,
      WhatsAppNotificationRepository notificationRepository) {
    this.properties = properties;
    this.whatsAppClient = whatsAppClient;
    this.notificationRepository = notificationRepository;
  }

  public WhatsAppSendResult sendSellerSosNotification(
      int sosId,
      String publicRef,
      int sellerId,
      int waveNumber,
      String recipientPhone,
      String partDescription) {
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
    if (recipientPhone == null || recipientPhone.isBlank()) {
      return WhatsAppSendResult.skipped("Seller has no configured WhatsApp phone number.");
    }

    String normalizedPhone = PhoneNumberNormalizer.normalize(recipientPhone);
    String sanitizedPart =
        partDescription == null || partDescription.isBlank()
            ? "Spare part"
            : partDescription.strip().replaceAll("\\s+", " ");
    if (publicRef == null || publicRef.isBlank()) {
      return WhatsAppSendResult.skipped("Missing persisted reference.");
    }

    if (!notificationRepository.tryClaimForSend(sosId, sellerId, waveNumber)) {
      return WhatsAppSendResult.duplicateSkipped();
    }

    try {
      Map<String, Object> payload = buildTemplatePayload(normalizedPhone, publicRef, sanitizedPart);
      WhatsAppSendResult result = whatsAppClient.sendTemplateMessage(payload);
      if (result.sent() && (result.messageId() == null || !result.messageId().matches("[!-~]{1,128}"))) {
        result = WhatsAppSendResult.uncertain("missing_id", "No usable provider message ID.");
      }
      if (result.sent()) {
        notificationRepository.markSent(sosId, sellerId, waveNumber, result.messageId());
      } else if (result.uncertain()) {
        notificationRepository.markUncertain(sosId, sellerId, waveNumber);
      } else {
        notificationRepository.markFailed(sosId, sellerId, waveNumber);
      }
      return result;
    } catch (RuntimeException ex) {
      // The provider may already have accepted the message. Never retry an unknown outcome.
      notificationRepository.markUncertain(sosId, sellerId, waveNumber);
      throw ex;
    }
  }

  Map<String, Object> buildTemplatePayload(
      String normalizedPhone, String publicRef, String partText) {
    Map<String, Object> bodyComponent =
        Map.of(
            "type",
            "body",
            "parameters",
            List.of(
                Map.of("type", "text", "text", publicRef),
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
}
