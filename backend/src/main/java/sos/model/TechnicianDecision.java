package sos.model;

/**
 * Technician review decisions on a potential alternative match for a specific SOS request.
 */
public enum TechnicianDecision {
  PENDING,
  APPROVE,
  REJECT;

  public static TechnicianDecision parseAction(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new IllegalArgumentException("Decision is required (APPROVE or REJECT)");
    }
    String normalized = raw.trim().toUpperCase();
    if ("APPROVE".equals(normalized)) {
      return APPROVE;
    }
    if ("REJECT".equals(normalized)) {
      return REJECT;
    }
    throw new IllegalArgumentException("Invalid decision '" + raw + "'. Allowed: APPROVE, REJECT");
  }
}
