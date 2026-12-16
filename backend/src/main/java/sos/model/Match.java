package sos.model;

import java.time.Instant;

/**
 * Candidate seller match produced for an SOS request, including rescue route, ranking score,
 * inventory backing, and optional technician approval metadata for potential alternatives.
 */
public record Match(
    Integer id,
    int sellerId,
    Integer inventoryItemId,
    String route,
    double score,
    String matchedPartNumber,
    String compatibilityClassification,
    boolean approvalRequired,
    String technicianDecision,
    String decisionNotes,
    Instant decidedAt,
    boolean stockReserved) {

  public Match(int sellerId, String route, double score) {
    this(null, sellerId, null, route, score, null, null, false, null, null, null, false);
  }

  public Match withStockReserved() {
    return new Match(
        id, sellerId, inventoryItemId, route, score, matchedPartNumber,
        compatibilityClassification, approvalRequired, technicianDecision,
        decisionNotes, decidedAt, true);
  }

  public boolean isDispatchEligible() {
    return !approvalRequired || "APPROVE".equals(technicianDecision);
  }
}
