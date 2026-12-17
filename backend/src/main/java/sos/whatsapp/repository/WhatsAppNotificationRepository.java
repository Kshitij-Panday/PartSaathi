package sos.whatsapp.repository;

import java.util.List;
import java.util.Optional;
import sos.whatsapp.model.WhatsAppNotificationRecord;
import sos.whatsapp.model.WhatsAppNotificationStatus;

/**
 * Persistent repository contract for outbound WhatsApp notifications and WAMID correlation.
 */
public interface WhatsAppNotificationRepository {

  boolean tryClaimForSend(int requestId, int sellerId, int waveNumber);

  void markSent(int requestId, int sellerId, int waveNumber, String outboundMessageId);

  void markFailed(int requestId, int sellerId, int waveNumber);

  void markUncertain(int requestId, int sellerId, int waveNumber);

  void updateDeliveryStatus(String outboundMessageId, WhatsAppNotificationStatus status);

  Optional<WhatsAppNotificationRecord> findByOutboundMessageId(String outboundMessageId);

  List<WhatsAppNotificationRecord> findByRequestIdAndSellerId(int requestId, int sellerId);
}
