package sos.model;

/**
 * Explicit policy for handling rows whose normalized part number matches an inactive item.
 */
public enum ImportInactivePolicy {
  SKIP,
  REACTIVATE_AND_UPDATE;

  public static ImportInactivePolicy fromStringOrDefault(String raw) {
    if (raw == null || raw.isBlank()) {
      return SKIP;
    }
    try {
      return ImportInactivePolicy.valueOf(raw.trim().toUpperCase());
    } catch (IllegalArgumentException ex) {
      throw new IllegalArgumentException(
          "Invalid inactivePolicy '" + raw + "'. Allowed: SKIP, REACTIVATE_AND_UPDATE");
    }
  }
}
