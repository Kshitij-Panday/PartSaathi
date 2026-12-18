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
import sos.delivery.model.DeliveryAssignmentStatus;

/**
 * JPA entity representing a simulated rider assignment for a delivery.
 */
@Entity
@Table(
    name = "delivery_assignments",
    uniqueConstraints =
        @UniqueConstraint(name = "uk_delivery_assignment_delivery_id", columnNames = "delivery_id"))
public class DeliveryAssignmentEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "delivery_id", nullable = false)
  private int deliveryId;

  @Column(name = "rider_name", nullable = false, length = 80)
  private String riderName;

  @Column(name = "vehicle_type", nullable = false, length = 60)
  private String vehicleType;

  @Column(name = "simulated_rider_id", nullable = false, length = 40)
  private String simulatedRiderId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private DeliveryAssignmentStatus status;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected DeliveryAssignmentEntity() {}

  public DeliveryAssignmentEntity(
      int deliveryId,
      String riderName,
      String vehicleType,
      String simulatedRiderId,
      DeliveryAssignmentStatus status,
      Instant createdAt,
      Instant updatedAt) {
    this.deliveryId = deliveryId;
    this.riderName = riderName;
    this.vehicleType = vehicleType;
    this.simulatedRiderId = simulatedRiderId;
    this.status = status;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
  }

  public Integer getId() { return id; }
  public int getDeliveryId() { return deliveryId; }
  public String getRiderName() { return riderName; }
  public void setRiderName(String riderName) { this.riderName = riderName; }
  public String getVehicleType() { return vehicleType; }
  public void setVehicleType(String vehicleType) { this.vehicleType = vehicleType; }
  public String getSimulatedRiderId() { return simulatedRiderId; }
  public void setSimulatedRiderId(String simulatedRiderId) { this.simulatedRiderId = simulatedRiderId; }
  public DeliveryAssignmentStatus getStatus() { return status; }
  public void setStatus(DeliveryAssignmentStatus status) { this.status = status; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
