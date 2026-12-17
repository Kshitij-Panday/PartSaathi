package sos.whatsapp.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import sos.whatsapp.reply.InboundSellerReplyParser;
import sos.whatsapp.reply.ParsedSellerReply;
import sos.whatsapp.reply.SellerReplyRoutingBoundary;

/**
 * Separates inbound WhatsApp message events from delivery status updates without logging
 * personal message content or credentials.
 */
@Service
public class WhatsAppWebhookProcessor {

  private static final Logger log = LoggerFactory.getLogger(WhatsAppWebhookProcessor.class);

  private final InboundSellerReplyParser replyParser;
  private final SellerReplyRoutingBoundary replyRouter;

  public WhatsAppWebhookProcessor(
      InboundSellerReplyParser replyParser, SellerReplyRoutingBoundary replyRouter) {
    this.replyParser = replyParser;
    this.replyRouter = replyRouter;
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
      if ("text".equals(type)) {
        String body = msg.path("text").path("body").asText("");
        ParsedSellerReply parsed = replyParser.parse(body);
        replyRouter.routeInboundReply(from, parsed, messageId);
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
      String status = statusNode.path("status").asText("unknown");
      log.info("WhatsApp delivery status update (messageId={}, status={}).", messageId, status);
    }
    return count;
  }

  public record WebhookProcessSummary(int messagesProcessed, int statusesProcessed) {}
}
