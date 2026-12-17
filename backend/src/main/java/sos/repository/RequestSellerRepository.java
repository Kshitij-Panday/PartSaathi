package sos.repository;

import java.util.Collection;

/**
 * Storage-agnostic repository contract for tracking per-request seller wave dispatch state.
 */
public interface RequestSellerRepository {

  boolean isUnlocked(int requestId, int sellerId);

  void markUnlocked(int requestId, Collection<Integer> sellerIds);
}
