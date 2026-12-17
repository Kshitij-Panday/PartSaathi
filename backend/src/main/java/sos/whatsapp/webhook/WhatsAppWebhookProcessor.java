package sos.whatsapp.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import sos.whatsapp.model.WhatsAppNotificationStatus;
import sos.whatsapp.reply.InboundSellerReplyParser;
import sos.whatsapp.reply.ParsedSellerReply;
import sos.whatsapp.reply.SellerReplyRoutingBoundary;
import sos.whatsapp.repository.WhatsAppNotificationRepository;

/**
 * Separates inbound WhatsApp message events from delivery status updates without logging
 * personal message content, phone numbers, or credentials.
 */
@Service
public class WhatsAppWebhookProcessor {

  private static final Logger log = LoggerFactory.getLogger(WhatsAppWebhookProcessor.class);

  private final InboundSellerReplyParser replyParser;
  private final SellerReplyRoutingBoundary replyRouter;
  private final WhatsAppNotificationRepository notificationRepository;

  public WhatsAppWebhookProcessor(
      InboundSellerReplyParser replyParser,
      SellerReplyRoutingBoundary replyRouter,
      WhatsAppNotificationRepository notificationRepository) {
    this.replyParser = replyParser;
    this.replyRouter = replyRouter;
    this.notificationRepository = notificationRepository;
  }

  public WebhookProcessSummary process(JsonNode root) {
    int messageCount = 0;
    int statusCount = 0;

    JsonNode entries = root.path("entry");
    if (!entries.isArray()) {
      return new WebhookProcessSummary(0, 0);
    }

    for (JsonNode entry : entries) {
      JsonNode changes = entry.path("changes");
      if (!changes.isArray()) {
        continue;
      }
      for (JsonNode change : changes) {
        JsonNode value = change.path("value");
        if (!value.isObject()) {
          continue;
        }
        messageCount += handleInboundMessages(value.path("messages"));
        statusCount += handleStatusUpdates(value.path("statuses"));
      }
    }

    return new WebhookProcessSummary(messageCount, statusCount);
  }

  private int handleInboundMessages(JsonNode messages) {
    if (!messages.isArray()) {
      return 0;
    }
    int count = 0;
    for (JsonNode msg : messages) {
      count++;
      String messageId = msg.path("id").asText("unknown");
      String from = msg.path("from").asText("");
      String type = msg.path("type").asText("");
      String replyToWamid = msg.path("context").path("id").asText("");
      if (replyToWamid.isBlank()) {
        replyToWamid = null;
      }
      if ("text".equals(type)) {
        String body = msg.path("text").path("body").asText("");
        ParsedSellerReply parsed = replyParser.parse(body);
        replyRouter.routeInboundReply(from, parsed, messageId, replyToWamid);
      } else {
        log.info("Ignored non-text WhatsApp inbound message (messageId={}, type={}).", messageId, type);
      }
    }
    return count;
  }

  private int handleStatusUpdates(JsonNode statuses) {
    if (!statuses.isArray()) {
      return 0;
    }
    int count = 0;
    for (JsonNode statusNode : statuses) {
      count++;
      String messageId = statusNode.path("id").asText("unknown");
      String rawStatus = statusNode.path("status").asText("unknown");
      WhatsAppNotificationStatus mapped = mapDeliveryStatus(rawStatus);
      if (mapped != null) {
        notificationRepository.updateDeliveryStatus(messageId, mapped);
      }
      log.info("WhatsApp delivery status update (messageId={}, status={}).", messageId, rawStatus);
    }
    return count;
  }

  private WhatsAppNotificationStatus mapDeliveryStatus(String rawStatus) {
    if (rawStatus == null) {
      return null;
    }
    return switch (rawStatus.strip().toUpperCase(Locale.ROOT)) {
      case "SENT" -> WhatsAppNotificationStatus.SENT;
      case "DELIVERED" -> WhatsAppNotificationStatus.DELIVERED;
      case "READ" -> WhatsAppNotificationStatus.READ;
      case "FAILED" -> WhatsAppNotificationStatus.FAILED;
      default -> null;
    };
  }

  public record WebhookProcessSummary(int messagesProcessed, int statusesProcessed) {}
}
