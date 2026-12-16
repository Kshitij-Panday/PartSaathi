package sos.model;

/**
 * Supported industrial spare-part component categories.
 */
public enum PartCategory {
  BEARING,
  BELT,
  MOTOR,
  SENSOR,
  VALVE,
  OTHER;

  public static PartCategory fromStringOrDefault(String raw) {
    if (raw == null || raw.isBlank()) {
      return OTHER;
    }
    try {
      return PartCategory.valueOf(raw.trim().toUpperCase());
    } catch (IllegalArgumentException ex) {
      throw new IllegalArgumentException(
          "Invalid category '"
              + raw
              + "'. Allowed: BEARING, BELT, MOTOR, SENSOR, VALVE, OTHER");
    }
  }
}
