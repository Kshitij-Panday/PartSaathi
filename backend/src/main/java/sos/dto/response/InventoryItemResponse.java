package sos.dto.response;

import java.time.Instant;
import java.util.Map;

/**
 * Outgoing representation of a persistent inventory item.
 */
public record InventoryItemResponse(
    int id,
    int sellerId,
    String sellerName,
    String partNumber,
    String normalizedPartNumber,
    String manufacturer,
    String description,
    String category,
    int quantity,
    Double price,
    Map<String, String> specifications,
    boolean active,
    String stockStatus,
    Instant updatedAt) {}
