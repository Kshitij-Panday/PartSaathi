package sos.delivery.model;

import java.time.Instant;

/**
 * Domain model representing a persisted coordinate update along a delivery route.
 */
public record DeliveryLocation(
    Integer id,
    int deliveryId,
    double latitude,
    double longitude,
    Instant recordedAt) {}
