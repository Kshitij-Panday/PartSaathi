package sos.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Outgoing representation of an SOS alternative candidate match for technician review and decision.
 */
public record SosAlternativeMatchResponse(
    int matchId,
    int sellerId,
    String sellerName,
    String route,
    int km,
    double credibility,
    String matchedPartNumber,
    String manufacturer,
    String description,
    Map<String, String> specifications,
    String classification,
    String verificationStatus,
    boolean approvalRequired,
    String evidenceReference,
    List<SpecDifferenceResponse> specificationDifferences,
    List<String> requiredChecks,
    String technicianDecision,
    String decisionNotes,
    Instant decidedAt,
    boolean stockReserved) {}
