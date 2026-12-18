package sos.repository.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * JPA entity representing a persisted location breadcrumb for a delivery.
 */
@Entity
@Table(
    name = "delivery_locations",
    indexes = @Index(name = "idx_delivery_locations_delivery_ts", columnList = "delivery_id, recorded_at"))
public class DeliveryLocationEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "delivery_id", nullable = false)
  private int deliveryId;

  @Column(nullable = false)
  private double latitude;

  @Column(nullable = false)
  private double longitude;

  @Column(name = "recorded_at", nullable = false)
  private Instant recordedAt;

  protected DeliveryLocationEntity() {}

  public DeliveryLocationEntity(
      int deliveryId, double latitude, double longitude, Instant recordedAt) {
    this.deliveryId = deliveryId;
    this.latitude = latitude;
    this.longitude = longitude;
    this.recordedAt = recordedAt;
  }

  public Integer getId() { return id; }
  public int getDeliveryId() { return deliveryId; }
  public double getLatitude() { return latitude; }
  public double getLongitude() { return longitude; }
  public Instant getRecordedAt() { return recordedAt; }
}
