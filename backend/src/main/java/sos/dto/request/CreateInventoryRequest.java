package sos.dto.request;

import java.util.Map;

/**
 * Request payload for creating a seller inventory record via POST /inventory.
 */
public record CreateInventoryRequest(
    Integer sellerId,
    String partNumber,
    String manufacturer,
    String description,
    String category,
    Integer quantity,
    Double price,
    Map<String, String> specifications) {}
