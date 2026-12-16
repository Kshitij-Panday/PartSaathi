package sos.dto.response;

import java.util.Map;

/**
 * Masked supplier stock entry shown inside alternative discovery responses.
 */
public record AlternativeInventoryStockResponse(
    int inventoryId,
    int sellerId,
    String sellerName,
    String manufacturer,
    String description,
    int quantity,
    Double price,
    Map<String, String> specifications,
    String stockStatus) {}
