package sos.whatsapp.repository.memory;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.whatsapp.model.WhatsAppNotificationRecord;
import sos.whatsapp.model.WhatsAppNotificationStatus;
import sos.whatsapp.repository.WhatsAppNotificationRepository;

/**
 * Thread-safe in-memory implementation of WhatsAppNotificationRepository for the "memory" profile.
 */
@Repository
@Profile("memory")
public class InMemoryWhatsAppNotificationRepository implements WhatsAppNotificationRepository {

  private final Map<NotificationKey, WhatsAppNotificationRecord> byKey = new ConcurrentHashMap<>();
  private final Map<String, NotificationKey> byOutboundWamid = new ConcurrentHashMap<>();
  private final Map<NotificationKey, Integer> attempts = new ConcurrentHashMap<>();
  private final AtomicInteger nextId = new AtomicInteger(1);

  @Override
  public synchronized boolean tryClaimForSend(int requestId, int sellerId, int waveNumber) {
    NotificationKey key = new NotificationKey(requestId, sellerId, waveNumber);
    WhatsAppNotificationRecord existing = byKey.get(key);
    if (existing == null && !findByRequestIdAndSellerId(requestId, sellerId).isEmpty()) return false;
    if (existing != null && (existing.status() != WhatsAppNotificationStatus.FAILED
        || existing.outboundMessageId() != null || attempts.get(key) >= 3)) {
      return false;
    }
    attempts.merge(key, 1, Integer::sum);
    Instant now = Instant.now();
    int id = existing != null ? existing.id() : nextId.getAndIncrement();
    Instant createdAt = existing != null ? existing.createdAt() : now;
    byKey.put(
        key,
        new WhatsAppNotificationRecord(
            id, requestId, sellerId, waveNumber, null, WhatsAppNotificationStatus.PENDING, createdAt, now));
    return true;
  }

  @Override
  public synchronized void markSent(
      int requestId, int sellerId, int waveNumber, String outboundMessageId) {
    NotificationKey key = new NotificationKey(requestId, sellerId, waveNumber);
    WhatsAppNotificationRecord existing = byKey.get(key);
    if (existing == null) {
      return;
    }
    String normalizedWamid = outboundMessageId == null || outboundMessageId.isBlank() ? null : outboundMessageId;
    if (normalizedWamid != null && byOutboundWamid.containsKey(normalizedWamid)) {
      throw new IllegalStateException("Duplicate outbound WAMID: " + normalizedWamid);
    }
    WhatsAppNotificationRecord updated =
        new WhatsAppNotificationRecord(
            existing.id(),
            requestId,
            sellerId,
            waveNumber,
            normalizedWamid,
            WhatsAppNotificationStatus.SENT,
            existing.createdAt(),
            Instant.now());
    byKey.put(key, updated);
    if (normalizedWamid != null) {
      byOutboundWamid.put(normalizedWamid, key);
    }
  }

  @Override
  public synchronized void markFailed(int requestId, int sellerId, int waveNumber) {
    updateStatusByKey(requestId, sellerId, waveNumber, WhatsAppNotificationStatus.FAILED);
  }

  @Override
  public synchronized void markUncertain(int requestId, int sellerId, int waveNumber) {
    updateStatusByKey(requestId, sellerId, waveNumber, WhatsAppNotificationStatus.UNCERTAIN);
  }

  private void updateStatusByKey(
      int requestId, int sellerId, int waveNumber, WhatsAppNotificationStatus status) {
    NotificationKey key = new NotificationKey(requestId, sellerId, waveNumber);
    WhatsAppNotificationRecord existing = byKey.get(key);
    if (existing == null) {
      return;
    }
    byKey.put(
        key,
        new WhatsAppNotificationRecord(
            existing.id(),
            requestId,
            sellerId,
            waveNumber,
            existing.outboundMessageId(),
            status,
            existing.createdAt(),
            Instant.now()));
  }

  @Override
  public synchronized void updateDeliveryStatus(
      String outboundMessageId, WhatsAppNotificationStatus status) {
    if (outboundMessageId == null || status == null) {
      return;
    }
    NotificationKey key = byOutboundWamid.get(outboundMessageId);
    if (key == null) {
      return;
    }
    WhatsAppNotificationRecord existing = byKey.get(key);
    if (existing == null || !existing.status().canTransitionDeliveryStatusTo(status)) {
      return;
    }
    byKey.put(
        key,
        new WhatsAppNotificationRecord(
            existing.id(),
            existing.requestId(),
            existing.sellerId(),
            existing.waveNumber(),
            existing.outboundMessageId(),
            status,
            existing.createdAt(),
            Instant.now()));
  }

  @Override
  public Optional<WhatsAppNotificationRecord> findByOutboundMessageId(String outboundMessageId) {
    if (outboundMessageId == null || outboundMessageId.isBlank()) {
      return Optional.empty();
    }
    NotificationKey key = byOutboundWamid.get(outboundMessageId);
    return key == null ? Optional.empty() : Optional.ofNullable(byKey.get(key));
  }

  @Override
  public List<WhatsAppNotificationRecord> findByRequestIdAndSellerId(int requestId, int sellerId) {
    return byKey.values().stream()
        .filter(r -> r.requestId() == requestId && r.sellerId() == sellerId)
        .toList();
  }

  private record NotificationKey(int requestId, int sellerId, int waveNumber) {}
}
