package sos.delivery.model;

import java.util.Set;

/**
 * Controlled delivery lifecycle state machine.
 */
public enum DeliveryStatus {
  CREATED,
  PICKUP_PENDING,
  READY_FOR_PICKUP,
  PICKED_UP,
  IN_TRANSIT,
  ARRIVED,
  DELIVERED,
  CANCELLED;

  public boolean canTransitionTo(DeliveryStatus next, DeliveryMethod method) {
    if (next == null || this == next) {
      return false;
    }
    if (this == DELIVERED || this == CANCELLED) {
      return false;
    }
    if (next == CANCELLED) {
      return true;
    }
    return switch (this) {
      case CREATED -> next == PICKUP_PENDING || next == READY_FOR_PICKUP;
      case PICKUP_PENDING -> next == READY_FOR_PICKUP;
      case READY_FOR_PICKUP ->
          method == DeliveryMethod.BUYER_PICKUP
              ? (next == PICKED_UP || next == ARRIVED || next == DELIVERED)
              : next == PICKED_UP;
      case PICKED_UP ->
          method == DeliveryMethod.BUYER_PICKUP
              ? (next == ARRIVED || next == DELIVERED)
              : (next == IN_TRANSIT || next == ARRIVED);
      case IN_TRANSIT ->
          method == DeliveryMethod.SELLER_DELIVERY
              ? (next == ARRIVED || next == DELIVERED)
              : next == ARRIVED;
      case ARRIVED -> next == DELIVERED;
      case DELIVERED, CANCELLED -> false;
    };
  }

  public boolean isTerminal() {
    return Set.of(DELIVERED, CANCELLED).contains(this);
  }
}
