package sos.dto.response;

import java.util.List;

/**
 * Outgoing payload for GET /inventory/alternatives?partNumber=...
 */
public record InventoryAlternativesResponse(
    String requestedPart, List<PartAlternativeResponse> alternatives) {}
