package sos.dto.response;

import java.util.List;

/**
 * Outgoing representation of a compatible alternative part, its technical differences, and masked available stock.
 */
public record PartAlternativeResponse(
    String partNumber,
    String category,
    String classification,
    String verificationStatus,
    boolean approvalRequired,
    String evidenceReference,
    List<SpecDifferenceResponse> specificationDifferences,
    List<String> requiredChecks,
    List<AlternativeInventoryStockResponse> availableInventory) {}
