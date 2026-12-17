package sos.whatsapp.service;

/**
 * Outcome of an outbound WhatsApp seller notification attempt.
 */
public record WhatsAppSendResult(
    boolean sent,
    boolean skipped,
    boolean duplicate,
    boolean uncertain,
    String messageId,
    String status,
    String detail) {

  public static WhatsAppSendResult sent(String messageId) {
    return new WhatsAppSendResult(
        true, false, false, false, messageId, "accepted", "Message accepted by Meta Cloud API.");
  }

  public static WhatsAppSendResult skipped(String detail) {
    return new WhatsAppSendResult(false, true, false, false, null, "skipped", detail);
  }

  public static WhatsAppSendResult duplicateSkipped() {
    return new WhatsAppSendResult(
        false,
        true,
        true,
        false,
        null,
        "duplicate",
        "Notification already sent for this SOS, seller, and wave.");
  }

  public static WhatsAppSendResult uncertain(String status, String detail) {
    return new WhatsAppSendResult(false, false, false, true, null, status, detail);
  }

  public static WhatsAppSendResult failed(String status, String detail) {
    return new WhatsAppSendResult(false, false, false, false, null, status, detail);
  }
}
