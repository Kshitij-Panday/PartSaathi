package sos.delivery.model;

/**
 * Supported spare-part fulfillment methods.
 */
public enum DeliveryMethod {
  BUYER_PICKUP,
  SELLER_DELIVERY,
  THIRD_PARTY;

  public static DeliveryMethod fromString(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new IllegalArgumentException("Delivery method is required");
    }
    try {
      return DeliveryMethod.valueOf(raw.trim().toUpperCase());
    } catch (IllegalArgumentException ex) {
      throw new IllegalArgumentException(
          "Invalid delivery method '" + raw + "'. Allowed: BUYER_PICKUP, SELLER_DELIVERY, THIRD_PARTY");
    }
  }
}
