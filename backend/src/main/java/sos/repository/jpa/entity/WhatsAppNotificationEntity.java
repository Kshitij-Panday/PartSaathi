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
import sos.whatsapp.model.WhatsAppNotificationStatus;

/**
 * Durable outbound WhatsApp notification record per request and supplier, even if approval changes wave order.
 */
@Entity
@Table(
    name = "whatsapp_notifications",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_wa_notif_req_seller",
          columnNames = {"request_id", "seller_id"}),
      @UniqueConstraint(name = "uk_wa_notif_outbound_wamid", columnNames = "outbound_message_id")
    })
public class WhatsAppNotificationEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "request_id", nullable = false)
  private int requestId;

  @Column(name = "seller_id", nullable = false)
  private int sellerId;

  @Column(nullable = false)
  private int attempts = 1;

  @Column(name = "wave_number", nullable = false)
  private int waveNumber;

  @Column(name = "outbound_message_id", length = 128)
  private String outboundMessageId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private WhatsAppNotificationStatus status;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected WhatsAppNotificationEntity() {}

  public WhatsAppNotificationEntity(
      int requestId,
      int sellerId,
      int waveNumber,
      String outboundMessageId,
      WhatsAppNotificationStatus status,
      Instant createdAt,
      Instant updatedAt) {
    this.requestId = requestId;
    this.sellerId = sellerId;
    this.waveNumber = waveNumber;
    this.outboundMessageId = outboundMessageId;
    this.status = status;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
  }

  public Integer getId() {
    return id;
  }

  public int getRequestId() {
    return requestId;
  }

  public int getSellerId() {
    return sellerId;
  }

  public int getWaveNumber() {
    return waveNumber;
  }

  public String getOutboundMessageId() {
    return outboundMessageId;
  }

  public void setOutboundMessageId(String outboundMessageId) {
    this.outboundMessageId = outboundMessageId;
  }

  public WhatsAppNotificationStatus getStatus() {
    return status;
  }

  public void setStatus(WhatsAppNotificationStatus status) {
    this.status = status;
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
