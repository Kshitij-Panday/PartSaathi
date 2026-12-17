package sos.model;

/**
 * Explicit policy for resolving rows whose normalized part number matches an active item.
 */
public enum ImportConflictPolicy {
  SKIP,
  ADD_TO_QUANTITY,
  REPLACE_QUANTITY;

  public static ImportConflictPolicy fromStringOrDefault(String raw) {
    if (raw == null || raw.isBlank()) {
      return SKIP;
    }
    try {
      return ImportConflictPolicy.valueOf(raw.trim().toUpperCase());
    } catch (IllegalArgumentException ex) {
      throw new IllegalArgumentException(
          "Invalid conflictPolicy '"
              + raw
              + "'. Allowed: SKIP, ADD_TO_QUANTITY, REPLACE_QUANTITY");
    }
  }
}
