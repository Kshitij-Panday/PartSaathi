package sos.whatsapp.repository.memory;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.whatsapp.model.InboundProcessingStatus;
import sos.whatsapp.repository.WhatsAppInboundMessageRepository;

/**
 * Thread-safe in-memory implementation of WhatsAppInboundMessageRepository for the "memory" profile.
 */
@Repository
@Profile("memory")
public class InMemoryWhatsAppInboundMessageRepository implements WhatsAppInboundMessageRepository {

  private final Map<String, InboundEntry> entries = new ConcurrentHashMap<>();

  @Override
  public synchronized boolean tryClaimInbound(String waMessageId) {
    if (waMessageId == null || waMessageId.isBlank()) {
      return false;
    }
    InboundEntry existing = entries.get(waMessageId);
    if (existing != null && existing.status() != InboundProcessingStatus.FAILED) {
      return false;
    }
    Instant now = Instant.now();
    entries.put(
        waMessageId,
        new InboundEntry(
            waMessageId,
            InboundProcessingStatus.PROCESSING,
            null,
            null,
            null,
            existing == null ? now : existing.createdAt(),
            now));
    return true;
  }

  @Override
  public synchronized void markProcessed(String waMessageId, Integer sellerId, Integer requestId) {
    InboundEntry existing = entries.get(waMessageId);
    if (existing == null) {
      return;
    }
    entries.put(
        waMessageId,
        new InboundEntry(
            waMessageId,
            InboundProcessingStatus.PROCESSED,
            sellerId,
            requestId,
            null,
            existing.createdAt(),
            Instant.now()));
  }

  @Override
  public synchronized void markIgnored(String waMessageId, String reason) {
    InboundEntry existing = entries.get(waMessageId);
    if (existing == null) {
      return;
    }
    entries.put(
        waMessageId,
        new InboundEntry(
            waMessageId,
            InboundProcessingStatus.IGNORED,
            null,
            null,
            reason,
            existing.createdAt(),
            Instant.now()));
  }

  @Override
  public synchronized void markFailed(String waMessageId, String reason) {
    InboundEntry existing = entries.get(waMessageId);
    if (existing == null) {
      return;
    }
    entries.put(
        waMessageId,
        new InboundEntry(
            waMessageId,
            InboundProcessingStatus.FAILED,
            existing.sellerId(),
            existing.requestId(),
            reason,
            existing.createdAt(),
            Instant.now()));
  }

  public InboundProcessingStatus getStatus(String waMessageId) {
    InboundEntry entry = entries.get(waMessageId);
    return entry == null ? null : entry.status();
  }

  private record InboundEntry(
      String waMessageId,
      InboundProcessingStatus status,
      Integer sellerId,
      Integer requestId,
      String reason,
      Instant createdAt,
      Instant updatedAt) {}
}
