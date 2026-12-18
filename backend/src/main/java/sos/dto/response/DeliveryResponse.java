package sos.dto.response;

import java.time.Instant;

public record DeliveryResponse(
    int id,
    int orderId,
    String publicRef,
    String partDescription,
    int buyerId,
    String buyerName,
    int sellerId,
    String sellerName,
    String method,
    String status,
    String pickupAddress,
    String destinationAddress,
    double pickupLat,
    double pickupLng,
    double destinationLat,
    double destinationLng,
    String providerType,
    boolean simulated,
    Instant estimatedArrivalAt,
    boolean otpRequired,
    boolean otpVerified,
    int otpAttemptsRemaining,
    DeliveryAssignmentResponse assignment,
    Instant createdAt,
    Instant updatedAt) {

  public record DeliveryAssignmentResponse(
      String riderName, String vehicleType, String simulatedRiderId, String status) {}
}
