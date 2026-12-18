package sos.delivery.model;

import java.time.Instant;

/**
 * Domain model representing a delivery linked to an accepted SOS order.
 */
public record Delivery(
    Integer id,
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
    Instant updatedAt) {}
