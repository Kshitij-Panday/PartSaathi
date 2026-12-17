package sos.whatsapp.repository;

/**
 * Persistent repository contract for inbound WhatsApp message idempotency and audit status.
 */
public interface WhatsAppInboundMessageRepository {

  boolean tryClaimInbound(String waMessageId);

  void markProcessed(String waMessageId, Integer sellerId, Integer requestId);

  void markIgnored(String waMessageId, String reason);

  void markFailed(String waMessageId, String reason);
}
