package sos.repository.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import sos.whatsapp.model.InboundProcessingStatus;

/**
 * Durable inbound WhatsApp WAMID log enforcing idempotent webhook processing.
 */
@Entity
@Table(
    name = "whatsapp_inbound_messages",
    uniqueConstraints =
        @UniqueConstraint(name = "uk_wa_inbound_wamid", columnNames = "wa_message_id"))
public class WhatsAppInboundMessageEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "wa_message_id", nullable = false, length = 128)
  private String waMessageId;

  @Enumerated(EnumType.STRING)
  @Column(name = "processing_status", nullable = false, length = 20)
  private InboundProcessingStatus processingStatus;

  @Column(name = "seller_id")
  private Integer sellerId;

  @Column(name = "request_id")
  private Integer requestId;

  @Column(name = "failure_reason", length = 250)
  private String failureReason;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected WhatsAppInboundMessageEntity() {}

  public WhatsAppInboundMessageEntity(
      String waMessageId,
      InboundProcessingStatus processingStatus,
      Instant createdAt,
      Instant updatedAt) {
    this.waMessageId = waMessageId;
    this.processingStatus = processingStatus;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
  }

  public Integer getId() {
    return id;
  }

  public String getWaMessageId() {
    return waMessageId;
  }

  public InboundProcessingStatus getProcessingStatus() {
    return processingStatus;
  }

  public void setProcessingStatus(InboundProcessingStatus processingStatus) {
    this.processingStatus = processingStatus;
  }

  public Integer getSellerId() {
    return sellerId;
  }

  public void setSellerId(Integer sellerId) {
    this.sellerId = sellerId;
  }

  public Integer getRequestId() {
    return requestId;
  }

  public void setRequestId(Integer requestId) {
    this.requestId = requestId;
  }

  public String getFailureReason() {
    return failureReason;
  }

  public void setFailureReason(String failureReason) {
    this.failureReason = failureReason;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant updatedAt) {
    this.updatedAt = updatedAt;
  }
}
