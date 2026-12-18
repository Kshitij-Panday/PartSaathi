package sos.delivery.provider;

import java.time.Instant;
import sos.delivery.model.DeliveryAssignmentStatus;

/**
 * Extensible logistics provider abstraction designed for future external adapters
 * (e.g., PorterDeliveryProvider, BorzoDeliveryProvider, ShiprocketDeliveryProvider).
 */
public interface DeliveryProvider {

  String providerCode();

  boolean isSimulated();

  ProviderQuote getQuote(ProviderQuoteRequest request);

  ProviderBooking createBooking(ProviderBookingRequest request);

  ProviderStatus getStatus(String externalBookingId);

  void cancelBooking(String externalBookingId);

  record ProviderQuoteRequest(
      double pickupLat, double pickupLng, double destinationLat, double destinationLng) {}

  record ProviderQuote(
      String providerCode, boolean simulated, int estimatedMinutes, String currency, double amount) {}

  record ProviderBookingRequest(
      int deliveryId,
      int orderId,
      String pickupAddress,
      String destinationAddress,
      double pickupLat,
      double pickupLng,
      double destinationLat,
      double destinationLng) {}

  record ProviderBooking(
      String providerCode,
      boolean simulated,
      String externalBookingId,
      String riderName,
      String vehicleType,
      String simulatedRiderId,
      Instant estimatedArrivalAt,
      DeliveryAssignmentStatus status) {}

  record ProviderStatus(
      String externalBookingId, DeliveryAssignmentStatus status, boolean simulated) {}
}
