package sos.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import sos.model.Match;

/**
 * Storage-agnostic repository contract for SOS match inspection, technician decisions,
 * and atomic acceptance/stock-reservation flags.
 */
public interface SosMatchRepository {

  List<Match> findByRequestId(int requestId);

  Optional<Match> findByRequestIdAndMatchId(int requestId, int matchId);

  Optional<Match> findByRequestIdAndSellerId(int requestId, int sellerId);

  Match recordTechnicianDecision(
      int requestId, int matchId, String decision, String notes, Instant decidedAt);

  void markStockReserved(int matchId);

  boolean tryClaimOpenRequestForAcceptance(int requestId, int acceptedSellerId);
}
