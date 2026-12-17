package sos.whatsapp.model;

/**
 * Lifecycle states for an outbound WhatsApp seller notification.
 */
public enum WhatsAppNotificationStatus {
  PENDING,
  SENT,
  FAILED,
  UNCERTAIN,
  DELIVERED,
  READ;

  /**
   * Enforces monotonic Meta delivery-status transitions so out-of-order SENT/DELIVERED callbacks
   * cannot overwrite more advanced states such as DELIVERED or READ.
   */
  public boolean canTransitionDeliveryStatusTo(WhatsAppNotificationStatus next) {
    if (next == null || this == next) {
      return false;
    }
    return switch (this) {
      case READ -> false;
      case DELIVERED -> next == READ;
      case SENT -> next == DELIVERED || next == READ || next == FAILED;
      case PENDING, FAILED, UNCERTAIN ->
          next == SENT || next == DELIVERED || next == READ || next == FAILED;
    };
  }
}
