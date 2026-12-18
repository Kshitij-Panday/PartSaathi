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
import sos.delivery.model.DeliveryMethod;
import sos.delivery.model.DeliveryStatus;

/**
 * JPA entity representing a delivery linked to an accepted SOS order.
 */
@Entity
@Table(
    name = "deliveries",
    uniqueConstraints = @UniqueConstraint(name = "uk_deliveries_order_id", columnNames = "order_id"))
public class DeliveryEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "order_id", nullable = false)
  private int orderId;

  @Column(name = "public_ref", length = 20)
  private String publicRef;

  @Column(name = "part_description", nullable = false, length = 160)
  private String partDescription;

  @Column(name = "buyer_id", nullable = false)
  private int buyerId;

  @Column(name = "seller_id", nullable = false)
  private int sellerId;

  @Enumerated(EnumType.STRING)
  @Column(name = "delivery_method", nullable = false, length = 30)
  private DeliveryMethod method;

  @Enumerated(EnumType.STRING)
  @Column(name = "delivery_status", nullable = false, length = 30)
  private DeliveryStatus status;

  @Column(name = "pickup_address", nullable = false, length = 240)
  private String pickupAddress;

  @Column(name = "destination_address", nullable = false, length = 240)
  private String destinationAddress;

  @Column(name = "pickup_lat", nullable = false)
  private double pickupLat;

  @Column(name = "pickup_lng", nullable = false)
  private double pickupLng;

  @Column(name = "destination_lat", nullable = false)
  private double destinationLat;

  @Column(name = "destination_lng", nullable = false)
  private double destinationLng;

  @Column(name = "provider_type", nullable = false, length = 40)
  private String providerType;

  @Column(name = "estimated_arrival_at")
  private Instant estimatedArrivalAt;

  @Column(name = "otp_hash", length = 160)
  private String otpHash;

  @Column(name = "otp_expires_at")
  private Instant otpExpiresAt;

  @Column(name = "otp_attempts", nullable = false)
  private int otpAttempts;

  @Column(name = "otp_verified", nullable = false)
  private boolean otpVerified;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected DeliveryEntity() {}

  public DeliveryEntity(
      int orderId,
      String publicRef,
      String partDescription,
      int buyerId,
      int sellerId,
      DeliveryMethod method,
      DeliveryStatus status,
      String pickupAddress,
      String destinationAddress,
      double pickupLat,
      double pickupLng,
      double destinationLat,
      double destinationLng,
      String providerType,
      Instant estimatedArrivalAt,
      String otpHash,
      Instant otpExpiresAt,
      int otpAttempts,
      boolean otpVerified,
      Instant createdAt,
      Instant updatedAt) {
    this.orderId = orderId;
    this.publicRef = publicRef;
    this.partDescription = partDescription;
    this.buyerId = buyerId;
    this.sellerId = sellerId;
    this.method = method;
    this.status = status;
    this.pickupAddress = pickupAddress;
    this.destinationAddress = destinationAddress;
    this.pickupLat = pickupLat;
    this.pickupLng = pickupLng;
    this.destinationLat = destinationLat;
    this.destinationLng = destinationLng;
    this.providerType = providerType;
    this.estimatedArrivalAt = estimatedArrivalAt;
    this.otpHash = otpHash;
    this.otpExpiresAt = otpExpiresAt;
    this.otpAttempts = otpAttempts;
    this.otpVerified = otpVerified;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
  }

  public Integer getId() { return id; }
  public int getOrderId() { return orderId; }
  public String getPublicRef() { return publicRef; }
  public String getPartDescription() { return partDescription; }
  public int getBuyerId() { return buyerId; }
  public int getSellerId() { return sellerId; }
  public DeliveryMethod getMethod() { return method; }
  public void setMethod(DeliveryMethod method) { this.method = method; }
  public DeliveryStatus getStatus() { return status; }
  public void setStatus(DeliveryStatus status) { this.status = status; }
  public String getPickupAddress() { return pickupAddress; }
  public void setPickupAddress(String pickupAddress) { this.pickupAddress = pickupAddress; }
  public String getDestinationAddress() { return destinationAddress; }
  public void setDestinationAddress(String destinationAddress) { this.destinationAddress = destinationAddress; }
  public double getPickupLat() { return pickupLat; }
  public void setPickupLat(double pickupLat) { this.pickupLat = pickupLat; }
  public double getPickupLng() { return pickupLng; }
  public void setPickupLng(double pickupLng) { this.pickupLng = pickupLng; }
  public double getDestinationLat() { return destinationLat; }
  public void setDestinationLat(double destinationLat) { this.destinationLat = destinationLat; }
  public double getDestinationLng() { return destinationLng; }
  public void setDestinationLng(double destinationLng) { this.destinationLng = destinationLng; }
  public String getProviderType() { return providerType; }
  public void setProviderType(String providerType) { this.providerType = providerType; }
  public Instant getEstimatedArrivalAt() { return estimatedArrivalAt; }
  public void setEstimatedArrivalAt(Instant estimatedArrivalAt) { this.estimatedArrivalAt = estimatedArrivalAt; }
  public String getOtpHash() { return otpHash; }
  public void setOtpHash(String otpHash) { this.otpHash = otpHash; }
  public Instant getOtpExpiresAt() { return otpExpiresAt; }
  public void setOtpExpiresAt(Instant otpExpiresAt) { this.otpExpiresAt = otpExpiresAt; }
  public int getOtpAttempts() { return otpAttempts; }
  public void setOtpAttempts(int otpAttempts) { this.otpAttempts = otpAttempts; }
  public boolean isOtpVerified() { return otpVerified; }
  public void setOtpVerified(boolean otpVerified) { this.otpVerified = otpVerified; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
