package sos.repository.jpa;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sos.repository.jpa.entity.WhatsAppNotificationEntity;
import sos.whatsapp.model.WhatsAppNotificationStatus;

interface SpringDataWhatsAppNotificationRepository
    extends JpaRepository<WhatsAppNotificationEntity, Integer> {

  Optional<WhatsAppNotificationEntity> findByRequestIdAndSellerIdAndWaveNumber(
      int requestId, int sellerId, int waveNumber);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<WhatsAppNotificationEntity> findForUpdateByOutboundMessageId(String outboundMessageId);

  Optional<WhatsAppNotificationEntity> findByOutboundMessageId(String outboundMessageId);

  List<WhatsAppNotificationEntity> findByRequestIdAndSellerId(int requestId, int sellerId);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      value =
          "INSERT INTO whatsapp_notifications "
              + "(request_id, seller_id, wave_number, attempts, outbound_message_id, status, created_at, updated_at) "
              + "VALUES (:requestId, :sellerId, :waveNumber, 1, NULL, :status, :now, :now) "
              + "ON CONFLICT (request_id, seller_id) DO NOTHING",
      nativeQuery = true)
  int insertInitialPendingIfAbsent(
      @Param("requestId") int requestId,
      @Param("sellerId") int sellerId,
      @Param("waveNumber") int waveNumber,
      @Param("status") String status,
      @Param("now") Instant now);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "UPDATE WhatsAppNotificationEntity n SET n.attempts = n.attempts + 1, n.status = :pendingStatus, n.updatedAt = :now "
          + "WHERE n.requestId = :requestId AND n.sellerId = :sellerId AND n.waveNumber = :waveNumber "
          + "AND n.status = :failedStatus AND n.outboundMessageId IS NULL AND n.attempts < 3")
  int claimFailedForRetry(
      @Param("requestId") int requestId,
      @Param("sellerId") int sellerId,
      @Param("waveNumber") int waveNumber,
      @Param("pendingStatus") WhatsAppNotificationStatus pendingStatus,
      @Param("failedStatus") WhatsAppNotificationStatus failedStatus,
      @Param("now") Instant now);
}
