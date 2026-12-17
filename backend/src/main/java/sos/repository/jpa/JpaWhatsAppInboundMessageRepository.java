package sos.repository.jpa;

import java.time.Instant;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sos.repository.jpa.entity.WhatsAppInboundMessageEntity;
import sos.whatsapp.model.InboundProcessingStatus;
import sos.whatsapp.repository.WhatsAppInboundMessageRepository;

/**
 * PostgreSQL/JPA implementation of WhatsAppInboundMessageRepository using unique WAMID constraint.
 */
@Repository
@Profile("!memory")
public class JpaWhatsAppInboundMessageRepository implements WhatsAppInboundMessageRepository {

  private final SpringDataWhatsAppInboundMessageRepository repository;

  public JpaWhatsAppInboundMessageRepository(
      SpringDataWhatsAppInboundMessageRepository repository) {
    this.repository = repository;
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean tryClaimInbound(String waMessageId) {
    if (waMessageId == null || waMessageId.isBlank()) {
      return false;
    }
    Instant now = Instant.now();
    // Atomic ON CONFLICT DO NOTHING avoids exception-driven rollbacks inside REQUIRES_NEW.
    if (repository.insertInitialProcessingIfAbsent(
            waMessageId, InboundProcessingStatus.PROCESSING.name(), now)
        > 0) {
      return true;
    }
    return repository.claimFailedForRetry(
            waMessageId,
            InboundProcessingStatus.PROCESSING,
            InboundProcessingStatus.FAILED,
            now)
        > 0;
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void markProcessed(String waMessageId, Integer sellerId, Integer requestId) {
    repository
        .findByWaMessageId(waMessageId)
        .ifPresent(
            entity -> {
              entity.setProcessingStatus(InboundProcessingStatus.PROCESSED);
              entity.setSellerId(sellerId);
              entity.setRequestId(requestId);
              entity.setFailureReason(null);
              entity.setUpdatedAt(Instant.now());
              repository.save(entity);
            });
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void markIgnored(String waMessageId, String reason) {
    repository
        .findByWaMessageId(waMessageId)
        .ifPresent(
            entity -> {
              entity.setProcessingStatus(InboundProcessingStatus.IGNORED);
              entity.setFailureReason(truncate(reason));
              entity.setUpdatedAt(Instant.now());
              repository.save(entity);
            });
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void markFailed(String waMessageId, String reason) {
    repository
        .findByWaMessageId(waMessageId)
        .ifPresent(
            entity -> {
              entity.setProcessingStatus(InboundProcessingStatus.FAILED);
              entity.setFailureReason(truncate(reason));
              entity.setUpdatedAt(Instant.now());
              repository.save(entity);
            });
  }

  private String truncate(String reason) {
    if (reason == null) return null;
    return reason.length() <= 250 ? reason : reason.substring(0, 250);
  }
}
