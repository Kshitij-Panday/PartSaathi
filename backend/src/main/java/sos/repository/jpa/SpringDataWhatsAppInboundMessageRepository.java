package sos.repository.jpa;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sos.repository.jpa.entity.WhatsAppInboundMessageEntity;
import sos.whatsapp.model.InboundProcessingStatus;

interface SpringDataWhatsAppInboundMessageRepository
    extends JpaRepository<WhatsAppInboundMessageEntity, Integer> {

  Optional<WhatsAppInboundMessageEntity> findByWaMessageId(String waMessageId);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      value =
          "INSERT INTO whatsapp_inbound_messages "
              + "(wa_message_id, processing_status, created_at, updated_at) "
              + "VALUES (:waMessageId, :status, :now, :now) "
              + "ON CONFLICT (wa_message_id) DO NOTHING",
      nativeQuery = true)
  int insertInitialProcessingIfAbsent(
      @Param("waMessageId") String waMessageId,
      @Param("status") String status,
      @Param("now") Instant now);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      "UPDATE WhatsAppInboundMessageEntity m "
          + "SET m.processingStatus = :processingStatus, m.failureReason = null, m.updatedAt = :now "
          + "WHERE m.waMessageId = :waMessageId AND m.processingStatus = :failedStatus")
  int claimFailedForRetry(
      @Param("waMessageId") String waMessageId,
      @Param("processingStatus") InboundProcessingStatus processingStatus,
      @Param("failedStatus") InboundProcessingStatus failedStatus,
      @Param("now") Instant now);
}
