package sos.dto.request;

public record CreateDeliveryRequest(
    String method,
    String pickupAddress,
    String destinationAddress,
    Double pickupLat,
    Double pickupLng,
    Double destinationLat,
    Double destinationLng) {}
