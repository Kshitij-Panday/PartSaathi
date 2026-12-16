package sos.dto.request;

import java.util.Map;

/**
 * Request payload for partially updating an inventory record via PATCH /inventory/{id}.
 */
public record UpdateInventoryRequest(
    String partNumber,
    String manufacturer,
    String description,
    String category,
    Integer quantity,
    Double price,
    Map<String, String> specifications,
    Boolean active) {}
