package sos.model;

import java.time.Instant;
import java.util.Map;

/**
 * Domain model representing a supplier's persistent spare-part inventory record.
 */
public record InventoryItem(
    Integer id,
    int sellerId,
    String sellerName,
    String partNumber,
    String normalizedPartNumber,
    String manufacturer,
    String description,
    PartCategory category,
    int quantity,
    Double price,
    Map<String, String> specifications,
    boolean active,
    Instant updatedAt) {

  public String stockStatus() {
    if (!active) {
      return "INACTIVE";
    }
    if (quantity <= 0) {
      return "OUT_OF_STOCK";
    }
    if (quantity <= 5) {
      return "LOW_STOCK";
    }
    return "IN_STOCK";
  }

  public static String normalizePartNumber(String raw) {
    if (raw == null) {
      return null;
    }
    return raw.trim().toUpperCase().replaceAll("\\s+", " ");
  }
}
