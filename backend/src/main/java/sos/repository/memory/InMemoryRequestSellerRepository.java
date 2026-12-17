package sos.repository.memory;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import sos.repository.RequestSellerRepository;

/**
 * In-memory RequestSellerRepository active when running with the "memory" profile.
 */
@Repository
@Profile("memory")
public class InMemoryRequestSellerRepository implements RequestSellerRepository {

  private final Map<Integer, Set<Integer>> unlocked =
      new ConcurrentHashMap<>();

  @Override
  public boolean isUnlocked(int requestId, int sellerId) {
    return unlocked.getOrDefault(requestId, Set.of()).contains(sellerId);
  }

  @Override
  public void markUnlocked(int requestId, Collection<Integer> sellerIds) {
    unlocked.computeIfAbsent(requestId, key -> ConcurrentHashMap.newKeySet())
        .addAll(sellerIds);
  }
}
