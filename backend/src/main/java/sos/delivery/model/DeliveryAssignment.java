package sos.delivery.model;

import java.time.Instant;

/**
 * Domain model representing a simulated rider assignment for a delivery.
 */
public record DeliveryAssignment(
    Integer id,
    int deliveryId,
    String riderName,
    String vehicleType,
    String simulatedRiderId,
    DeliveryAssignmentStatus status,
    Instant createdAt,
    Instant updatedAt) {}
