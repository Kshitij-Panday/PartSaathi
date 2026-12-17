package sos.repository.jpa;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sos.repository.jpa.entity.WhatsAppNotificationEntity;
import sos.whatsapp.model.WhatsAppNotificationRecord;
import sos.whatsapp.model.WhatsAppNotificationStatus;
import sos.whatsapp.repository.WhatsAppNotificationRepository;

/**
 * PostgreSQL/JPA implementation of WhatsAppNotificationRepository.
 */
@Repository
@Profile("!memory")
public class JpaWhatsAppNotificationRepository implements WhatsAppNotificationRepository {

  private final SpringDataWhatsAppNotificationRepository repository;

  public JpaWhatsAppNotificationRepository(SpringDataWhatsAppNotificationRepository repository) {
    this.repository = repository;
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean tryClaimForSend(int requestId, int sellerId, int waveNumber) {
    Instant now = Instant.now();
    // Atomic ON CONFLICT DO NOTHING avoids exception-driven rollbacks inside REQUIRES_NEW.
    if (repository.insertInitialPendingIfAbsent(
            requestId, sellerId, waveNumber, WhatsAppNotificationStatus.PENDING.name(), now)
        > 0) {
      return true;
    }
    return repository.claimFailedForRetry(
            requestId,
            sellerId,
            waveNumber,
            WhatsAppNotificationStatus.PENDING,
            WhatsAppNotificationStatus.FAILED,
            now)
        > 0;
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void markSent(int requestId, int sellerId, int waveNumber, String outboundMessageId) {
    repository
        .findByRequestIdAndSellerIdAndWaveNumber(requestId, sellerId, waveNumber)
        .ifPresent(
            entity -> {
              String normalized =
                  outboundMessageId == null || outboundMessageId.isBlank()
                      ? null
                      : outboundMessageId;
              entity.setOutboundMessageId(normalized);
              entity.setStatus(WhatsAppNotificationStatus.SENT);
              entity.setUpdatedAt(Instant.now());
              repository.save(entity);
            });
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void markFailed(int requestId, int sellerId, int waveNumber) {
    updateStatus(requestId, sellerId, waveNumber, WhatsAppNotificationStatus.FAILED);
  }

  @Override
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void markUncertain(int requestId, int sellerId, int waveNumber) {
    updateStatus(requestId, sellerId, waveNumber, WhatsAppNotificationStatus.UNCERTAIN);
  }

  private void updateStatus(
      int requestId, int sellerId, int waveNumber, WhatsAppNotificationStatus status) {
    repository
        .findByRequestIdAndSellerIdAndWaveNumber(requestId, sellerId, waveNumber)
        .ifPresent(
            entity -> {
              entity.setStatus(status);
              entity.setUpdatedAt(Instant.now());
              repository.save(entity);
            });
  }

  @Override
  @Transactional
  public void updateDeliveryStatus(String outboundMessageId, WhatsAppNotificationStatus status) {
    if (outboundMessageId == null || outboundMessageId.isBlank() || status == null) {
      return;
    }
    repository
        .findForUpdateByOutboundMessageId(outboundMessageId)
        .ifPresent(
            entity -> {
              if (!entity.getStatus().canTransitionDeliveryStatusTo(status)) {
                return;
              }
              entity.setStatus(status);
              entity.setUpdatedAt(Instant.now());
              repository.save(entity);
            });
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<WhatsAppNotificationRecord> findByOutboundMessageId(String outboundMessageId) {
    if (outboundMessageId == null || outboundMessageId.isBlank()) {
      return Optional.empty();
    }
    return repository.findByOutboundMessageId(outboundMessageId).map(this::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public List<WhatsAppNotificationRecord> findByRequestIdAndSellerId(int requestId, int sellerId) {
    return repository.findByRequestIdAndSellerId(requestId, sellerId).stream()
        .map(this::toDomain)
        .toList();
  }

  private WhatsAppNotificationRecord toDomain(WhatsAppNotificationEntity entity) {
    return new WhatsAppNotificationRecord(
        entity.getId(),
        entity.getRequestId(),
        entity.getSellerId(),
        entity.getWaveNumber(),
        entity.getOutboundMessageId(),
        entity.getStatus(),
        entity.getCreatedAt(),
        entity.getUpdatedAt());
  }
}
