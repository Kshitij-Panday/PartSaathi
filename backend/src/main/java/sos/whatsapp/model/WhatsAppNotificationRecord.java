package sos.whatsapp.model;

import java.time.Instant;

/**
 * Domain view of a durable outbound WhatsApp notification for one (SOS, seller, wave).
 */
public record WhatsAppNotificationRecord(
    Integer id,
    int requestId,
    int sellerId,
    int waveNumber,
    String outboundMessageId,
    WhatsAppNotificationStatus status,
    Instant createdAt,
    Instant updatedAt) {}
